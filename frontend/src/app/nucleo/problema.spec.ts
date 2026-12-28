import { HttpErrorResponse } from '@angular/common/http';
import { aProblema } from './problema';

describe('aProblema', () => {
  it('usa el código, el mensaje y los campos que da la API', () => {
    const errores = [{ campo: 'usuario', mensaje: 'Escribe tu usuario' }];
    const error = new HttpErrorResponse({
      status: 400,
      error: {
        codigo: 'DATOS_NO_VALIDOS',
        detail: 'Revisa los campos',
        correlationId: 'c',
        errores,
      },
    });

    expect(aProblema(error)).toEqual({
      codigo: 'DATOS_NO_VALIDOS',
      mensaje: 'Revisa los campos',
      errores,
      correlationId: 'c',
    });
  });

  it('distingue la falta de conexión del tiempo agotado', () => {
    const sinRed = new HttpErrorResponse({ status: 0, error: new TypeError('Failed to fetch') });
    const agotado = new HttpErrorResponse({
      status: 0,
      error: new DOMException('signal timed out', 'TimeoutError'),
    });

    expect(aProblema(sinRed).codigo).toBe('SIN_CONEXION');
    expect(aProblema(agotado).codigo).toBe('SIN_RESPUESTA');
  });

  it.each([
    ['la página de error de un proxy', new HttpErrorResponse({ status: 502, error: '<html>' })],
    ['un fallo de la propia PWA', new Error('detalle interno')],
  ])('no enseña detalles técnicos con %s', (_caso, error) => {
    const { codigo, mensaje } = aProblema(error);

    expect(codigo).toBe('ERROR_INTERNO');
    expect(mensaje).toContain('Inténtalo de nuevo');
  });
});
