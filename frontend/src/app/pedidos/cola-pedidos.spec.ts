import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { IDBFactory } from 'fake-indexeddb';
import 'fake-indexeddb/auto';
import { Almacen } from '../nucleo/almacen';
import { Configuracion } from '../nucleo/configuracion';
import { Sesion } from '../nucleo/sesion';
import { prepararApp, problema, respuestaLogin } from '../pruebas';
import { PedidoEnCola } from './cola-pedidos';
import { PeticionPedido } from './pedido';

const TALLERES = { id: 'CLI-0007', nombre: 'Talleres Ficticios', estado: 'ACTIVO' };
const TORNILLO = {
  id: 'PRD-0042',
  descripcion: 'Tornillo M6',
  unidad: 'caja',
  estado: 'ACTIVO',
  disponible: 35,
};
const PEDIDO = {
  id: 'PED-0181',
  clienteId: 'CLI-0007',
  clienteNombre: 'Talleres Ficticios',
  estado: 'PENDIENTE_RESERVA',
  lineas: [{ numero: 1, productoId: 'PRD-0042', cantidad: 10 }],
  fechaRegistro: '2026-12-18T09:15:01Z',
};
const LISTA_PEDIDOS = '/api/v1/pedidos?pagina=0';

describe('Pedidos sin conexión', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;
  let esperas: number[];

  beforeEach(() => {
    vi.stubGlobal('indexedDB', new IDBFactory()); // Un dispositivo nuevo en cada test.
    vi.stubGlobal('confirm', () => true);
    // Los reintentos no corren solos: cada test los lanza cuando quiere.
    esperas = [];
    const original = globalThis.setTimeout;
    vi.stubGlobal('setTimeout', (accion: () => void, ms?: number, ...resto: unknown[]) => {
      if (ms !== undefined && ms >= 2_000 && ms !== 5_000) {
        esperas.push(ms);
        reintentar = accion;
        return 0;
      }
      return original(accion, ms, ...resto);
    });
  });
  afterEach(() => {
    pagina.remove();
    TestBed.resetTestingModule();
    vi.unstubAllGlobals();
  });
  let reintentar: () => void;

  const entrar = (usuarioId: string) => {
    const login = respuestaLogin(['COMERCIAL'], `token-${usuarioId}`);
    TestBed.inject(Sesion).entrar('usuario', 'clave').subscribe();
    servidor
      .expectOne('/api/v1/auth/login')
      .flush({ ...login, usuario: { ...login.usuario, id: usuarioId } });
  };
  /** Abre la app como si se acabara de arrancar: solo queda lo que haya en IndexedDB. */
  const abrir = async (ruta: string, { cola = true, usuario = 'USR-003' } = {}) => {
    pagina?.remove();
    TestBed.resetTestingModule();
    servidor = prepararApp();
    vi.stubGlobal('fetch', async () => Response.json({ colaSinConexion: cola }));
    await TestBed.inject(Configuracion).cargar();
    entrar(usuario);
    harness = await RouterTestingHarness.create(ruta);
    pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina);
  };
  const texto = () => pagina.textContent?.replace(/\s+/g, ' ') ?? '';
  const vea = (esperado: string) => vi.waitFor(() => expect(texto()).toContain(esperado));
  const boton = (nombre: string) =>
    Array.from(pagina.querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === nombre || b.textContent?.trim() === nombre,
    );
  const pulsar = (nombre: string) =>
    vi.waitFor(() => {
      const elemento = boton(nombre);
      expect(elemento, nombre).toBeDefined();
      elemento!.click();
    });
  const lista = (contenido: object[]) => ({
    contenido,
    pagina: 0,
    tamano: 20,
    totalElementos: contenido.length,
    totalPaginas: 1,
  });
  const peticion = (url: string) => vi.waitFor(() => servidor.expectOne(url));
  const envio = () => peticion('/api/v1/pedidos');
  const cuerpo = (enviada: TestRequest) => enviada.request.body as PeticionPedido;
  const sinRed = (enviada: TestRequest) => enviada.error(new ProgressEvent('error'));
  const fallar = (enviada: TestRequest, codigo: string, status: number, extra: object = {}) =>
    enviada.flush(problema(codigo, `Mensaje de ${codigo}`, extra), {
      status,
      statusText: 'Error',
      headers: { 'Retry-After': '30' },
    });
  const buscar = (recurso: string, q: string) => {
    const campo = pagina.querySelector<HTMLInputElement>(`#${recurso}-q`)!;
    campo.value = q;
    campo.dispatchEvent(new Event('input'));
    campo.form!.querySelector('button')!.click();
    return peticion(`/api/v1/${recurso}?q=${q}&pagina=0`);
  };
  const prepararPedido = async () => {
    (await buscar('clientes', 'talleres')).flush(lista([TALLERES]));
    await pulsar('Elegir Talleres Ficticios, CLI-0007');
    (await buscar('productos', 'tornillo')).flush(lista([TORNILLO]));
    await pulsar('Añadir Tornillo M6, PRD-0042');
    await vi.waitFor(() => expect(pagina.querySelector('#cantidad-PRD-0042')).not.toBeNull());
    escribirCantidad('10');
  };
  const escribirCantidad = (cantidad: string) => {
    const campo = pagina.querySelector<HTMLInputElement>('#cantidad-PRD-0042')!;
    campo.value = cantidad;
    campo.dispatchEvent(new Event('input'));
  };
  const enElDispositivo = () => TestBed.inject(Almacen).leerTodos<PedidoEnCola>('cola');
  /** Un pedido guardado sin red, con la pantalla de confirmación a la vista. */
  const guardarSinRed = async () => {
    await abrir('/nuevo-pedido');
    await prepararPedido();
    await pulsar('Guardar pedido');
    const primera = await envio();
    sinRed(primera);
    await vea('Pedido guardado en este dispositivo');
    return cuerpo(primera);
  };
  const volverLaRed = () => window.dispatchEvent(new Event('online'));

  describe('cola', () => {
    it('sin red guarda el pedido, avisa y lo envía una sola vez al volver la conexión', async () => {
      const original = await guardarSinRed();
      expect(texto()).toContain('aún no tiene el stock confirmado');
      expect(texto()).toContain('1 pedido sin enviar');
      expect(await enElDispositivo()).toHaveLength(1);

      volverLaRed();
      const segunda = await envio();
      volverLaRed(); // Otro aviso con el envío en marcha no manda un segundo a la vez.
      servidor.expectNone('/api/v1/pedidos');

      expect(cuerpo(segunda)).toEqual(original);
      expect(segunda.request.headers.get('X-Intento')).toBe('2');
      segunda.flush(PEDIDO);
      await vea('Pedido PED-0181 registrado');
      expect(texto()).not.toContain('sin enviar');
      expect(await enElDispositivo()).toEqual([]);
      servidor.expectNone('/api/v1/pedidos');
    });

    it('reintenta a los 2, 4 y 8 segundos, y después espera', async () => {
      await guardarSinRed();

      for (let i = 0; i < 3; i++) {
        await vi.waitFor(() => expect(esperas).toHaveLength(i + 1));
        reintentar();
        sinRed(await envio());
      }
      await vi.waitFor(async () => expect((await enElDispositivo())[0].envio.intentos).toBe(4));
      await harness.fixture.whenStable();

      expect(esperas).toEqual([2_000, 4_000, 8_000]);
    });

    it('respeta la espera que pide el servidor', async () => {
      await abrir('/nuevo-pedido');
      await prepararPedido();
      await pulsar('Guardar pedido');
      fallar(await envio(), 'SERVICIO_NO_DISPONIBLE', 503);
      await vea('Pedido guardado en este dispositivo');

      expect(esperas).toEqual([30_000]);
    });

    it('sobrevive a cerrar la app, y al entrar se envía el mismo', async () => {
      const original = await guardarSinRed();

      await abrir('/clientes');

      const enviada = await envio();
      expect(cuerpo(enviada)).toEqual(original);
      enviada.flush(PEDIDO);
      await vi.waitFor(async () => expect(await enElDispositivo()).toEqual([]));
    });

    it('no envía ni enseña los pedidos de otra persona', async () => {
      await guardarSinRed();

      await abrir('/pedidos', { usuario: 'USR-004' });
      (await peticion(LISTA_PEDIDOS)).flush(lista([]));
      await vea('Todavía no hay pedidos');
      volverLaRed();
      await harness.fixture.whenStable();

      servidor.expectNone('/api/v1/pedidos');
      expect(texto()).not.toContain('Talleres');
      expect(await enElDispositivo()).toHaveLength(1);
    });

    it('un pedido que falla no impide enviar el siguiente', async () => {
      await guardarSinRed();
      await pulsar('Crear otro pedido');
      await vi.waitFor(() => expect(pagina.querySelector('#clientes-q')).not.toBeNull());
      await prepararPedido();
      await pulsar('Guardar pedido');
      sinRed(await envio());
      await vea('2 pedidos sin enviar');

      volverLaRed();
      const primero = await envio();
      fallar(primero, 'ERROR_INTERNO', 500);
      const segundo = await envio();

      expect(cuerpo(segundo).idOrigen).not.toBe(cuerpo(primero).idOrigen);
      segundo.flush(PEDIDO);
      await vea('1 pedido sin enviar');
    });
  });

  describe('conflicto', () => {
    const provocar = async () => {
      const original = await guardarSinRed();
      volverLaRed();
      const extra = { lineas: [{ productoId: 'PRD-0042', solicitado: 10, disponible: 4 }] };
      fallar(await envio(), 'STOCK_INSUFICIENTE', 409, extra);
      await vea('El pedido no se ha podido registrar');
      return original;
    };

    it('no se reintenta, y al corregirlo se envía un pedido nuevo', async () => {
      const original = await provocar();
      const reintentos = esperas.length;
      volverLaRed();
      servidor.expectNone('/api/v1/pedidos');
      expect(esperas).toHaveLength(reintentos);

      await pulsar('Corregir el pedido');
      await vea('Disponible: 4 caja');
      expect(await enElDispositivo()).toEqual([]);
      escribirCantidad('4');
      await pulsar('Guardar pedido');

      const nuevo = await envio();
      expect(cuerpo(nuevo).idOrigen).not.toBe(original.idOrigen);
      expect(cuerpo(nuevo).lineas).toEqual([{ productoId: 'PRD-0042', cantidad: 4 }]);
      nuevo.flush(PEDIDO);
      await vea('Pedido PED-0181 registrado');
    });

    it('desde la lista se corrige, sigue ahí al reabrir la app y se puede descartar', async () => {
      await provocar();

      await abrir('/pedidos');
      (await peticion(LISTA_PEDIDOS)).flush(lista([]));
      await vea('No se ha podido registrar');
      servidor.expectNone('/api/v1/pedidos');

      await pulsar('Descartar el pedido de Talleres Ficticios');
      await vea('Pedido descartado');
      expect(await enElDispositivo()).toEqual([]);
    });

    it('corregirlo no pisa otro pedido a medias', async () => {
      await provocar();
      await abrir('/nuevo-pedido');
      await prepararPedido();

      await harness.navigateByUrl('/clientes');
      void TestBed.inject(Router).navigateByUrl('/pedidos');
      (await peticion(LISTA_PEDIDOS)).flush(lista([]));
      await pulsar('Corregir el pedido de Talleres Ficticios');

      await vea('Tienes otro pedido a medias');
      expect(await enElDispositivo()).toHaveLength(1);
    });
  });

  it('la lista se actualiza cuando llega un pedido de la cola', async () => {
    await guardarSinRed();
    await abrir('/pedidos');
    (await peticion(LISTA_PEDIDOS)).flush(lista([]));

    (await envio()).flush(PEDIDO);

    (await peticion(LISTA_PEDIDOS)).flush(lista([]));
    await vea('Ver PED-0181');
  });

  describe('borrador (REQ-09)', () => {
    it('se recupera al reabrir la app, con la disponibilidad al día', async () => {
      await abrir('/nuevo-pedido');
      await prepararPedido();

      await abrir('/nuevo-pedido');
      const consulta = '/api/v1/productos?ids=PRD-0042&tamano=50';
      (await peticion(consulta)).flush(lista([{ ...TORNILLO, disponible: 3 }]));

      await vea('Hemos recuperado el pedido');
      await vea('Disponible: 3 caja');
      expect(pagina.querySelector<HTMLInputElement>('#cantidad-PRD-0042')?.value).toBe('10');
    });

    it('vaciado, no vuelve', async () => {
      await abrir('/nuevo-pedido');
      await prepararPedido();
      await pulsar('Vaciar pedido');

      await abrir('/nuevo-pedido');
      await harness.fixture.whenStable();

      servidor.expectNone(() => true);
      expect(texto()).not.toContain('Talleres');
    });

    // INC-01: el servidor pudo recibirlo justo antes del cierre.
    it('si la app se cierra durante el envío, al volver se reenvía ese y no otro', async () => {
      await abrir('/nuevo-pedido');
      await prepararPedido();
      await pulsar('Guardar pedido');
      const original = cuerpo(await envio()); // Sin respuesta.

      await abrir('/clientes');

      expect(cuerpo(await envio())).toEqual(original);
    });
  });

  describe('con el interruptor apagado (R4-11)', () => {
    it('no encola, pero al reabrir la app el reenvío sigue siendo el mismo pedido', async () => {
      await abrir('/nuevo-pedido', { cola: false });
      await prepararPedido();
      await pulsar('Guardar pedido');
      const primera = await envio();
      sinRed(primera);
      await vea('No hay conexión');
      expect(await enElDispositivo()).toEqual([]);
      expect(esperas).toEqual([]);

      await abrir('/nuevo-pedido', { cola: false });
      await pulsar('Reenviar pedido');

      expect(cuerpo(await envio())).toEqual(cuerpo(primera));
    });

    it('sin red vale la última configuración leída', async () => {
      await abrir('/clientes');
      TestBed.resetTestingModule();
      servidor = prepararApp();
      vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')));
      const configuracion = TestBed.inject(Configuracion);
      expect(configuracion.colaSinConexion()).toBe(false);

      await configuracion.cargar();

      expect(configuracion.colaSinConexion()).toBe(true);
    });
  });

  it('sin red se busca entre lo ya consultado', async () => {
    await abrir('/nuevo-pedido');
    (await buscar('clientes', 'talleres')).flush(lista([TALLERES]));
    await vea('1 resultado');

    sinRed(await buscar('clientes', 'ficticios'));
    await vea('Sin conexión. Solo aparece lo que ya has consultado');
    expect(boton('Elegir Talleres Ficticios, CLI-0007')).toBeDefined();

    sinRed(await buscar('clientes', 'otro'));
    await vea('No has consultado antes nada que coincida con «otro»');
  });
});
