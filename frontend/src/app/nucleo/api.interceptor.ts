import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { version } from '../../../package.json';
import { API, ESPERA_MAXIMA_MS } from './api';
import { Sesion } from './sesion';

/**
 * Prepara cada petición a la API: token, cabeceras del contrato (§3) y tiempo máximo de espera (§9.3).
 *
 * Si el servidor rechaza el token, cierra la sesión y lleva al acceso, recordando la página para volver a ella.
 */
export const apiInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  if (!peticion.url.startsWith(`${API}/`)) {
    return siguiente(peticion);
  }

  const sesion = inject(Sesion);
  const router = inject(Router);
  const token = sesion.token();

  let cabeceras = peticion.headers
    .set('X-Version-Cliente', version)
    // Sin red, el service worker respondería un 504 propio y no se distinguiría de un fallo del servidor.
    .set('ngsw-bypass', 'true');
  // Quien reintenta una operación pone su propio identificador, para que todos los intentos compartan el mismo.
  if (!cabeceras.has('X-Correlation-Id')) {
    cabeceras = cabeceras.set('X-Correlation-Id', crypto.randomUUID());
  }
  if (token) {
    cabeceras = cabeceras.set('Authorization', `Bearer ${token}`);
  }

  return siguiente(
    peticion.clone({ headers: cabeceras, timeout: peticion.timeout ?? ESPERA_MAXIMA_MS }),
  ).pipe(
    catchError((error: unknown) => {
      const rechazado = error instanceof HttpErrorResponse && error.status === 401;
      // Un 401 que llega tarde, cuando ya se ha vuelto a entrar, no debe cerrar la sesión nueva.
      if (rechazado && token !== null && token === sesion.token()) {
        sesion.cerrar();
        void router.navigate(['/acceso'], {
          queryParams: { volver: router.url, caducada: true },
        });
      }
      return throwError(() => error);
    }),
  );
};
