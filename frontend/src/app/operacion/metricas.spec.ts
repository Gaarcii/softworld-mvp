import { HttpTestingController } from '@angular/common/http/testing';
import { RouterTestingHarness } from '@angular/router/testing';
import { iniciarSesion, prepararApp, problema } from '../pruebas';

const METRICAS = {
  generadoEn: '2026-12-18T10:30:00Z',
  contandoDesde: '2026-12-18T08:00:00Z',
  pedidosPorEstado: { PENDIENTE_RESERVA: 4, CONFIRMADO: 12, RECHAZADO: 1 },
  pedidosDuplicados: 0,
  reenviosAbsorbidos: 3,
  pedidosPendientesMasDe30Min: 2,
  erroresSincronizacionUltimaHora: 5,
  errores5xxUltimaHora: 0,
  latenciaP95CrearPedidoMs: 420,
  latenciaP95ConsultarPedidoMs: null,
};

describe('Métricas', () => {
  let servidor: HttpTestingController;
  let harness: RouterTestingHarness;
  let pagina: HTMLElement;

  beforeEach(async () => {
    servidor = prepararApp();
    iniciarSesion(servidor, ['OPERACION']);
    harness = await RouterTestingHarness.create('/metricas');
    pagina = harness.fixture.nativeElement as HTMLElement;
  });
  afterEach(() => servidor.verify());

  const responder = async (cuerpo: object, status = 200) => {
    const peticion = await vi.waitFor(() => servidor.expectOne('/api/v1/operacion/metricas'));
    peticion.flush(cuerpo, { status, statusText: 'Respuesta' });
    await harness.fixture.whenStable();
  };
  const tarjeta = (nombre: string) =>
    Array.from(pagina.querySelectorAll('dl div')).find(
      (div) => div.querySelector('dt')?.textContent?.trim() === nombre,
    );
  const valor = (nombre: string) => tarjeta(nombre)?.querySelector('dd')?.textContent?.trim();
  const actualizar = () =>
    Array.from(pagina.querySelectorAll('button'))
      .find((boton) => boton.textContent?.trim() === 'Actualizar')!
      .click();

  it('enseña cada métrica con su valor', async () => {
    await responder(METRICAS);

    expect(valor('Pendiente de reserva')).toBe('4');
    expect(valor('Confirmado')).toBe('12');
    expect(valor('Rechazado')).toBe('1');
    expect(valor('Más de 30 minutos esperando al almacén')).toBe('2');
    expect(valor('Pedidos duplicados')).toBe('0');
    expect(valor('Reenvíos sin duplicar el pedido')).toBe('3');
    expect(valor('Errores al enviar pedidos')).toBe('5');
    expect(valor('Fallos del servidor')).toBe('0');
    expect(valor('Tiempo para crear un pedido')).toBe('420 ms');
  });

  it('sin peticiones en la última hora, no enseña un tiempo de 0', async () => {
    await responder(METRICAS);

    expect(valor('Tiempo para consultar un pedido')).toBe('Sin datos');
  });

  it('avisa con texto, y no solo con color, si hay pedidos duplicados', async () => {
    await responder(METRICAS);
    expect(tarjeta('Pedidos duplicados')?.textContent).toContain('Correcto');

    actualizar();
    await responder({ ...METRICAS, pedidosDuplicados: 1 });
    expect(tarjeta('Pedidos duplicados')?.textContent).toContain('Error');
  });

  it('si al actualizar falla, avisa y no deja los datos anteriores', async () => {
    await responder(METRICAS);

    actualizar();
    await responder(problema('SERVICIO_NO_DISPONIBLE', 'El servicio no responde.'), 503);

    expect(pagina.querySelector('main [role=alert]')?.textContent).toContain(
      'El servicio no responde.',
    );
    expect(pagina.querySelector('dl')).toBeNull();
  });
});
