import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Sesion } from '../nucleo/sesion';
import { iniciarSesion, prepararApp, problema, respuestaLogin } from '../pruebas';
import { PeticionPedido } from './pedido';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const TALLERES = { id: 'CLI-0007', nombre: 'Talleres Ficticios del Norte', estado: 'ACTIVO' };
const TORNILLO = {
  id: 'PRD-0042',
  descripcion: 'Tornillo M6',
  unidad: 'caja',
  estado: 'ACTIVO',
  disponible: 35,
};
const TUERCA = { ...TORNILLO, id: 'PRD-0051', descripcion: 'Tuerca M6', disponible: 2 };
const PEDIDO = {
  id: 'PED-0181',
  clienteId: 'CLI-0007',
  clienteNombre: 'Talleres Ficticios del Norte',
  estado: 'PENDIENTE_RESERVA',
  lineas: [{ numero: 1, productoId: 'PRD-0042', cantidad: 10 }],
  fechaRegistro: '2026-12-18T09:15:01Z',
};

// Sin IndexedDB ni config.json: la cola está apagada (R4-11). Con ella, en cola-pedidos.spec.ts.
describe('Nuevo pedido', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;

  beforeEach(async () => {
    servidor = prepararApp();
    iniciarSesion(servidor, ['COMERCIAL']);
    harness = await RouterTestingHarness.create('/nuevo-pedido');
    pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina);
  });
  afterEach(() => {
    servidor.verify();
    pagina.remove();
  });

  const estable = () => harness.fixture.whenStable();
  const lista = (contenido: object[]) => ({
    contenido,
    pagina: 0,
    tamano: 20,
    totalElementos: contenido.length,
    totalPaginas: 1,
  });
  const escribir = (selector: string, texto: string) => {
    const campo = pagina.querySelector<HTMLInputElement>(selector)!;
    campo.value = texto;
    campo.dispatchEvent(new Event('input'));
    return campo;
  };
  const boton = (texto: string) =>
    Array.from(pagina.querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === texto || b.textContent?.trim() === texto,
    );
  const pulsar = async (texto: string) => {
    boton(texto)!.click();
    await estable();
  };
  const buscar = async (recurso: string, q: string, contenido: object[]) => {
    escribir(`#${recurso}-q`, q).form!.querySelector('button')!.click();
    const url = `/api/v1/${recurso}?q=${q}&pagina=0`;
    (await vi.waitFor(() => servidor.expectOne(url))).flush(lista(contenido));
    await estable();
  };
  const elegirTalleres = async () => {
    await buscar('clientes', 'talleres', [TALLERES]);
    await pulsar('Elegir Talleres Ficticios del Norte, CLI-0007');
  };
  const prepararPedido = async (cantidad = '10') => {
    await elegirTalleres();
    await buscar('productos', 'm6', [TORNILLO, TUERCA]);
    await pulsar('Añadir Tornillo M6, PRD-0042');
    escribir('#cantidad-PRD-0042', cantidad);
    await estable();
  };
  // Sale un poco después de pulsar: antes se guarda en el dispositivo.
  const envio = (): Promise<TestRequest> => vi.waitFor(() => servidor.expectOne('/api/v1/pedidos'));
  const cuerpo = (peticion: TestRequest) => peticion.request.body as PeticionPedido;
  const guardar = (texto = 'Guardar pedido') => {
    boton(texto)!.click();
    return envio();
  };
  const finDelEnvio = async () => {
    await vi.waitFor(() => expect(boton('Guardando…')).toBeUndefined());
    await estable();
  };
  const responder = async (peticion: TestRequest, respuesta: object, status: number) => {
    peticion.flush(respuesta, { status, statusText: 'Respuesta' });
    await finDelEnvio();
  };
  const cortar = async (peticion: TestRequest) => {
    peticion.error(new ProgressEvent('error'));
    await finDelEnvio();
  };
  const alertas = () =>
    Array.from(pagina.querySelectorAll('main [role=alert]'))
      .map((alerta) => alerta.textContent?.trim())
      .join('');

  it('envía el pedido con el formato del contrato y enseña el registrado', async () => {
    await prepararPedido();

    const peticion = await guardar();

    const { idOrigen, fechaCreacionCliente, ...resto } = cuerpo(peticion);
    expect(idOrigen).toMatch(UUID);
    expect(new Date(fechaCreacionCliente).toISOString()).toBe(fechaCreacionCliente);
    expect(resto).toEqual({
      clienteId: 'CLI-0007',
      lineas: [{ productoId: 'PRD-0042', cantidad: 10 }],
    });
    expect(peticion.request.headers.get('X-Intento')).toBe('1');

    await responder(peticion, PEDIDO, 201);

    expect(document.activeElement?.textContent).toBe('Pedido PED-0181 registrado');
    expect(pagina.querySelector('main dl')?.textContent).toContain('Pendiente de que el almacén');

    await pulsar('Crear otro pedido');
    expect(pagina.querySelector('h2#titulo-lineas')?.textContent).toContain('(0)');
    expect(document.activeElement?.id).toBe('clientes-q');
  });

  it('dos pulsaciones seguidas hacen un solo envío', async () => {
    await prepararPedido();

    boton('Guardar pedido')!.click();
    boton('Guardar pedido')!.click();

    await responder(await envio(), PEDIDO, 201); // expectOne falla si hay dos.
  });

  it('el teclado pasa de elegir el cliente a buscar productos, y de añadir a la cantidad', async () => {
    await elegirTalleres();
    expect(document.activeElement?.id).toBe('productos-q');

    await buscar('productos', 'm6', [TORNILLO]);
    await pulsar('Añadir Tornillo M6, PRD-0042');
    const cantidad = document.activeElement as HTMLInputElement;
    expect(cantidad.id).toBe('cantidad-PRD-0042');
    expect([cantidad.selectionStart, cantidad.selectionEnd]).toEqual([0, 1]);
  });

  describe('antes de enviar', () => {
    it('pide el cliente y al menos un producto', async () => {
      await pulsar('Guardar pedido');
      expect(alertas()).toContain('Elige un cliente');
      expect(alertas()).toContain('Añade al menos un producto');
      expect(document.activeElement?.id).toBe('clientes-q');

      await elegirTalleres();
      await pulsar('Guardar pedido');
      expect(document.activeElement?.id).toBe('productos-q');
    });

    it.each(['', '0', '1.5', '1,5', '-3', '1e3', '10000', 'diez'])(
      'no acepta «%s» como cantidad',
      async (cantidad) => {
        await prepararPedido(cantidad);

        await pulsar('Guardar pedido');

        const campo = pagina.querySelector('#cantidad-PRD-0042')!;
        expect(campo.getAttribute('aria-invalid')).toBe('true');
        expect(document.activeElement).toBe(campo);
        expect(pagina.querySelector('#nota-PRD-0042')?.textContent).toContain('entre 1 y 9999');
      },
    );

    it('añadir dos veces el mismo producto no repite la línea ni pierde la cantidad', async () => {
      await prepararPedido('7');

      await pulsar('Añadir Tornillo M6, PRD-0042');

      const campos = pagina.querySelectorAll<HTMLInputElement>('[id^=cantidad-]');
      expect(Array.from(campos).map((campo) => campo.value)).toEqual(['7']);
    });

    it('avisa si no hay suficiente, pero deja que decida el servidor', async () => {
      await prepararPedido('36');
      expect(pagina.querySelector('#nota-PRD-0042')?.textContent).toContain('35 caja');

      await responder(await guardar(), PEDIDO, 201);
    });
  });

  // INC-01 y R4-01: el pedido puede haber llegado aunque la respuesta no.
  describe('si no se sabe si llegó', () => {
    it('reenvía exactamente lo mismo, con el mismo idOrigen', async () => {
      await prepararPedido();
      const primera = await guardar();
      await cortar(primera);
      expect(alertas()).toContain('no se duplicará');

      const segunda = await guardar('Reenviar pedido');

      expect(cuerpo(segunda)).toEqual(cuerpo(primera));
      expect(segunda.request.headers.get('X-Intento')).toBe('2');
      expect(segunda.request.headers.get('X-Correlation-Id')).toBe(
        primera.request.headers.get('X-Correlation-Id'),
      );
      await responder(segunda, PEDIDO, 200);
      expect(pagina.querySelector('h1')?.textContent).toBe('Pedido PED-0181 registrado');
    });

    it.each([429, 500, 502, 503])('trata igual un %i', async (status) => {
      await prepararPedido();
      const primera = await guardar();
      await responder(primera, problema('ERROR', 'Ha ocurrido un error.'), status);

      const segunda = await guardar('Reenviar pedido');

      expect(cuerpo(segunda).idOrigen).toBe(cuerpo(primera).idOrigen);
      await responder(segunda, PEDIDO, 200);
    });

    it('no deja cambiar el pedido', async () => {
      await prepararPedido();
      await cortar(await guardar());

      expect(pagina.querySelector<HTMLInputElement>('#cantidad-PRD-0042')?.readOnly).toBe(true);
      expect(boton('Quitar Tornillo M6')).toBeUndefined();
      expect(boton('Cambiar cliente')).toBeUndefined();
    });

    it('se puede descartar, y el siguiente es otro pedido', async () => {
      await prepararPedido();
      const primera = await guardar();
      await cortar(primera);
      await pulsar('Descartar y empezar otro');

      await prepararPedido();
      const otro = await guardar();

      expect(cuerpo(otro).idOrigen).not.toBe(cuerpo(primera).idOrigen);
      await responder(otro, PEDIDO, 201);
    });

    it('si caduca la sesión, al volver a entrar se reenvía el mismo', async () => {
      await prepararPedido();
      const primera = await guardar();
      primera.flush(problema('NO_AUTENTICADO', 'Tu sesión ha caducado.'), {
        status: 401,
        statusText: 'Unauthorized',
      });
      await vi.waitFor(() => expect(TestBed.inject(Router).url).toContain('/acceso'));

      iniciarSesion(servidor, ['COMERCIAL'], 'nuevo');
      await harness.navigateByUrl('/nuevo-pedido');
      const segunda = await guardar('Reenviar pedido');

      expect(cuerpo(segunda)).toEqual(cuerpo(primera));
      await responder(segunda, PEDIDO, 201);
    });
  });

  describe('si el servidor lo rechaza', () => {
    it('sin stock, señala el producto y al corregirlo es un pedido nuevo', async () => {
      await prepararPedido();
      const primera = await guardar();
      const lineas = [{ productoId: 'PRD-0042', solicitado: 10, disponible: 4 }];
      await responder(
        primera,
        problema('STOCK_INSUFICIENTE', 'No hay unidades suficientes de 1 producto.', { lineas }),
        409,
      );
      expect(alertas()).toBe('No hay unidades suficientes de 1 producto.');
      expect(pagina.querySelector('#nota-PRD-0042')?.textContent).toContain('4 caja');

      escribir('#cantidad-PRD-0042', '4');
      const segunda = await guardar();

      expect(cuerpo(segunda).idOrigen).not.toBe(cuerpo(primera).idOrigen);
      expect(cuerpo(segunda).lineas).toEqual([{ productoId: 'PRD-0042', cantidad: 4 }]);
      await responder(segunda, PEDIDO, 201);
    });

    it('con un producto inactivo, averigua cuál es y no lo reenvía', async () => {
      await prepararPedido();
      await pulsar('Añadir Tuerca M6, PRD-0051');
      (await guardar()).flush(problema('PRODUCTO_NO_VALIDO', 'Hay productos inactivos.'), {
        status: 422,
        statusText: 'Unprocessable',
      });
      const consulta = '/api/v1/productos?ids=PRD-0042,PRD-0051&tamano=50';
      (await vi.waitFor(() => servidor.expectOne(consulta))).flush(
        lista([TORNILLO, { ...TUERCA, estado: 'INACTIVO' }]),
      );
      await estable();

      expect(pagina.querySelector('#nota-PRD-0051')?.textContent).toContain('ya no se puede pedir');
      expect(pagina.querySelector('#nota-PRD-0042')).toBeNull();
      await pulsar('Guardar pedido');
      expect(document.activeElement?.id).toBe('cantidad-PRD-0051');
    });
  });

  describe('borrador', () => {
    it('se conserva al cambiar de página', async () => {
      await prepararPedido('7');

      await harness.navigateByUrl('/clientes');
      await harness.navigateByUrl('/nuevo-pedido');

      expect(pagina.querySelector('main')?.textContent).toContain('Talleres Ficticios del Norte');
      expect(pagina.querySelector<HTMLInputElement>('#cantidad-PRD-0042')?.value).toBe('7');
    });

    it('no lo ve otra persona que entre en el mismo dispositivo', async () => {
      await prepararPedido();
      const pendiente = await guardar();

      const otra = respuestaLogin(['COMERCIAL'], 'otro');
      TestBed.inject(Sesion).cerrar();
      TestBed.inject(Sesion).entrar('otra', 'clave').subscribe();
      servidor
        .expectOne('/api/v1/auth/login')
        .flush({ ...otra, usuario: { ...otra.usuario, id: 'USR-004' } });
      await responder(pendiente, PEDIDO, 201);

      expect(pagina.querySelector('h1')?.textContent).toBe('Nuevo pedido');
      expect(pagina.querySelector('main')?.textContent).not.toContain('Talleres');
    });
  });
});
