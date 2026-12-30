import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Rol } from '../nucleo/usuario';
import { iniciarSesion, prepararApp, problema } from '../pruebas';

const RESUMEN = {
  id: 'PED-0180',
  clienteId: 'CLI-0007',
  clienteNombre: 'Talleres Ficticios del Norte',
  estado: 'PENDIENTE_RESERVA',
  numeroLineas: 2,
  fechaRegistro: '2026-12-18T09:15:01Z',
};
const PEDIDO = {
  ...RESUMEN,
  lineas: [
    { numero: 1, productoId: 'PRD-0042', cantidad: 10, reserva: { estado: 'PENDIENTE' } },
    { numero: 2, productoId: 'PRD-0051', cantidad: 2, reserva: { estado: 'PENDIENTE' } },
  ],
};
const CREACION = {
  estadoAnterior: null,
  estadoNuevo: 'PENDIENTE_RESERVA',
  usuarioId: 'USR-003',
  rol: 'COMERCIAL',
  fecha: '2026-12-18T09:15:01Z',
};
const RECHAZO = {
  estadoAnterior: 'PENDIENTE_RESERVA',
  estadoNuevo: 'RECHAZADO',
  usuarioId: 'USR-008',
  rol: 'ALMACEN',
  fecha: '2026-12-18T10:02:40Z',
  motivo: 'Material dañado',
};
const URL_PEDIDO = '/api/v1/pedidos/PED-0180';
const URL_PRODUCTOS = '/api/v1/productos?ids=PRD-0042,PRD-0051&tamano=2';

describe('Pedidos', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;

  beforeEach(() => (servidor = prepararApp()));
  afterEach(() => {
    servidor.verify();
    pagina.remove();
  });

  const abrir = async (ruta: string, rol: Rol = 'COMERCIAL') => {
    iniciarSesion(servidor, [rol]);
    harness = await RouterTestingHarness.create(ruta);
    pagina = harness.fixture.nativeElement as HTMLElement;
    document.body.append(pagina);
  };
  // Mientras hay una petición sin responder, whenStable() no termina: por eso se espera a que llegue.
  const peticion = (url: string) => vi.waitFor(() => servidor.expectOne(url));
  const responder = async (url: string, cuerpo: object, status = 200) =>
    (await peticion(url)).flush(cuerpo, { status, statusText: 'Respuesta' });
  const estable = () => harness.fixture.whenStable();
  const lista = (contenido: object[], total = contenido.length, numero = 0) => ({
    contenido,
    pagina: numero,
    tamano: 20,
    totalElementos: total,
    totalPaginas: Math.ceil(total / 20),
  });
  const boton = (texto: string) =>
    Array.from(pagina.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto);
  const estado = () => pagina.querySelector('main [role=status]')?.textContent?.trim();
  const alerta = () => pagina.querySelector('main [role=alert]')?.textContent?.trim();
  const texto = () => pagina.querySelector('main')?.textContent?.replace(/\s+/g, ' ');
  const url = () => TestBed.inject(Router).url;

  describe('lista', () => {
    it('enseña los pedidos, y cada uno lleva a su detalle sin perder los filtros', async () => {
      await abrir('/pedidos?estado=PENDIENTE_RESERVA');
      await responder('/api/v1/pedidos?estado=PENDIENTE_RESERVA&pagina=0', lista([RESUMEN]));
      await estable();

      expect(estado()).toBe('1 pedido');
      const enlace = pagina.querySelector('main li a')!;
      expect(enlace.getAttribute('href')).toBe('/pedidos/PED-0180?estado=PENDIENTE_RESERVA');
      expect(enlace.textContent).toContain('Talleres Ficticios del Norte');
      expect(enlace.textContent).toContain('Pendiente de reserva');
      expect(enlace.textContent).toContain('2 productos');
      expect(pagina.querySelector<HTMLSelectElement>('#estado')?.value).toBe('PENDIENTE_RESERVA');
    });

    it('al cambiar el estado vuelve a la primera página y conserva el cliente', async () => {
      await abrir('/pedidos?clienteId=CLI-0007&pagina=1');
      await responder('/api/v1/pedidos?clienteId=CLI-0007&pagina=1', lista([RESUMEN], 21, 1));
      await estable();

      const selector = pagina.querySelector<HTMLSelectElement>('#estado')!;
      selector.value = 'CONFIRMADO';
      selector.dispatchEvent(new Event('change'));
      await responder('/api/v1/pedidos?estado=CONFIRMADO&clienteId=CLI-0007&pagina=0', lista([]));
      await estable();

      expect(url()).toBe('/pedidos?estado=CONFIRMADO&clienteId=CLI-0007');
      expect(estado()).toBe('No hay pedidos con estos filtros.');
    });

    it('se puede quitar el filtro de cliente', async () => {
      await abrir('/pedidos?clienteId=CLI-0007');
      await responder('/api/v1/pedidos?clienteId=CLI-0007&pagina=0', lista([RESUMEN]));
      await estable();

      boton('Ver todos los clientes')!.click();
      await responder('/api/v1/pedidos?pagina=0', lista([RESUMEN]));
      await estable();

      expect(url()).toBe('/pedidos');
      expect(document.activeElement).toBe(pagina.querySelector('main [role=status]'));
    });

    it('pasa de página', async () => {
      await abrir('/pedidos');
      await responder('/api/v1/pedidos?pagina=0', lista([RESUMEN], 21));
      await estable();
      expect(estado()).toBe('21 pedidos. Página 1 de 2');

      boton('Siguiente')!.click();
      await responder('/api/v1/pedidos?pagina=1', lista([RESUMEN], 21, 1));
      await estable();

      expect(estado()).toBe('21 pedidos. Página 2 de 2');
      expect(boton('Siguiente')).toBeUndefined();
    });

    it('un estado o una página que no existen en la dirección no cuentan', async () => {
      await abrir('/pedidos?estado=ENVIADO&pagina=-1');
      await responder('/api/v1/pedidos?pagina=0', lista([]));
      await estable();

      expect(estado()).toBe('Todavía no hay pedidos.');
    });

    it('si falla lo dice, y se puede repetir', async () => {
      await abrir('/pedidos');
      (await peticion('/api/v1/pedidos?pagina=0')).error(new ProgressEvent('error'));
      await estable();
      expect(alerta()).toContain('No hay conexión');

      boton('Actualizar')!.click();
      await responder('/api/v1/pedidos?pagina=0', lista([RESUMEN]));
      await estable();

      expect(alerta()).toBe('');
      expect(estado()).toBe('1 pedido');
    });
  });

  describe('detalle', () => {
    it('enseña el estado, los productos y el historial', async () => {
      await abrir('/pedidos/PED-0180?estado=RECHAZADO');
      await responder(URL_PEDIDO, { ...PEDIDO, estado: 'RECHAZADO', motivo: 'Material dañado' });
      await responder(`${URL_PEDIDO}/historial`, [CREACION, RECHAZO]);
      const tornillo = { id: 'PRD-0042', descripcion: 'Tornillo M6', unidad: 'caja' };
      await responder(URL_PRODUCTOS, lista([tornillo]));
      await estable();

      expect(pagina.querySelector('dd.estado')?.textContent).toBe('Rechazado');
      expect(texto()).toContain('Tornillo M6 · PRD-0042');
      expect(texto()).toContain('Cantidad: 10 caja');
      expect(texto()).toContain('PRD-0051'); // Sin descripción, al menos el código.
      const cambios = Array.from(pagina.querySelectorAll('ol li'));
      expect(cambios).toHaveLength(2);
      expect(cambios[0].textContent).toContain('Pedido registrado');
      expect(cambios[1].textContent).toContain('Rechazado');
      expect(cambios[1].textContent).toContain('Almacén');
      expect(cambios[1].textContent).toContain('Motivo: Material dañado');
      expect(pagina.querySelector('main a')?.getAttribute('href')).toBe(
        '/pedidos?estado=RECHAZADO',
      );
    });

    it.each<[Rol, boolean, boolean]>([
      ['ALMACEN', true, false],
      ['SOPORTE', false, true],
      ['ADMINISTRACION', false, true],
    ])('%s solo pide lo que su rol permite ver', async (rol, productos, cliente) => {
      await abrir('/pedidos/PED-0180', rol);
      await responder(URL_PEDIDO, PEDIDO);
      await responder(`${URL_PEDIDO}/historial`, [CREACION]);
      if (productos) {
        await responder(URL_PRODUCTOS, lista([]));
      }
      await estable();

      expect(texto()).toContain('PRD-0042');
      expect(pagina.querySelector('a[href="/clientes/CLI-0007"]') !== null).toBe(cliente);
    });

    // DEF-DAM-01: el estado que vale es el del servidor.
    it('si al actualizar falla, no deja el estado anterior como si fuera el actual', async () => {
      await abrir('/pedidos/PED-0180', 'SOPORTE');
      await responder(URL_PEDIDO, PEDIDO);
      await responder(`${URL_PEDIDO}/historial`, [CREACION]);
      await estable();

      boton('Actualizar estado')!.click();
      (await peticion(URL_PEDIDO)).error(new ProgressEvent('error'));
      await responder(`${URL_PEDIDO}/historial`, [CREACION]);
      await estable();

      expect(alerta()).toContain('No hay conexión');
      expect(pagina.querySelector('dd.estado')).toBeNull();
      expect(pagina.querySelector('ol')).toBeNull();

      boton('Actualizar estado')!.click();
      await responder(URL_PEDIDO, { ...PEDIDO, estado: 'CONFIRMADO' });
      await responder(`${URL_PEDIDO}/historial`, [CREACION]);
      await estable();
      expect(pagina.querySelector('dd.estado')?.textContent).toBe('Confirmado');
    });

    it('un pedido ajeno o que no existe enseña el mensaje del servidor', async () => {
      await abrir('/pedidos/PED-9999');
      const error = problema('PEDIDO_NO_ENCONTRADO', 'No encontramos ese pedido.');
      await responder('/api/v1/pedidos/PED-9999', error, 404);
      await responder('/api/v1/pedidos/PED-9999/historial', error, 404);
      await estable();

      expect(alerta()).toBe('No encontramos ese pedido.');
      expect(boton('Actualizar estado')).toBeUndefined();
    });
  });
});
