import { HttpErrorResponse } from '@angular/common/http';

/** Un campo rechazado por el servidor (contrato §8, `DATOS_NO_VALIDOS`). */
export interface CampoNoValido {
  campo: string;
  mensaje: string;
}

/** Un producto sin unidades suficientes (contrato §7.5, `STOCK_INSUFICIENTE`). */
export interface LineaSinStock {
  productoId: string;
  solicitado: number;
  disponible: number;
}

/** Error de la API (Problem Details, contrato §8) o fallo de red, listo para enseñarlo. */
export interface Problema {
  /** `codigo` del contrato, o `SIN_CONEXION` y `SIN_RESPUESTA`, que son propios de la PWA. */
  codigo: string;
  /** Texto para la persona usuaria: qué ha pasado y qué puede hacer. */
  mensaje: string;
  errores: CampoNoValido[];
  /** Solo con `STOCK_INSUFICIENTE`. */
  lineas?: LineaSinStock[];
  correlationId?: string;
}

/** Traduce cualquier error de HttpClient a un mensaje comprensible (R4-08). */
export function aProblema(error: unknown): Problema {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return sinRespuesta(error);
    }
    const cuerpo: unknown = error.error;
    if (esProblemDetails(cuerpo)) {
      return {
        codigo: cuerpo.codigo,
        mensaje: cuerpo.detail,
        errores: cuerpo.errores ?? [],
        lineas: cuerpo.lineas,
        correlationId: cuerpo.correlationId,
      };
    }
  }
  // Una respuesta sin el formato del contrato no viene del backend: es de un proxy o de un fallo de la PWA.
  return {
    codigo: 'ERROR_INTERNO',
    mensaje: 'El servicio no está disponible. Inténtalo de nuevo en unos minutos.',
    errores: [],
  };
}

function sinRespuesta(error: HttpErrorResponse): Problema {
  if (error.error instanceof DOMException && error.error.name === 'TimeoutError') {
    return {
      codigo: 'SIN_RESPUESTA',
      mensaje: 'El servidor tarda demasiado en responder. Inténtalo de nuevo.',
      errores: [],
    };
  }
  return {
    codigo: 'SIN_CONEXION',
    mensaje: 'No hay conexión con el servidor. Comprueba tu red y vuelve a intentarlo.',
    errores: [],
  };
}

interface ProblemDetails {
  codigo: string;
  detail: string;
  errores?: CampoNoValido[];
  lineas?: LineaSinStock[];
  correlationId?: string;
}

function esProblemDetails(cuerpo: unknown): cuerpo is ProblemDetails {
  return (
    typeof cuerpo === 'object' &&
    cuerpo !== null &&
    'codigo' in cuerpo &&
    typeof cuerpo.codigo === 'string' &&
    'detail' in cuerpo &&
    typeof cuerpo.detail === 'string'
  );
}
