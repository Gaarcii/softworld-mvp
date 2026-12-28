import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, TitleStrategy, withComponentInputBinding } from '@angular/router';
import { routes } from './app.routes';
import { apiInterceptor } from './nucleo/api.interceptor';
import { Sesion } from './nucleo/sesion';
import { TituloPagina } from './nucleo/titulo';
import { Rol } from './nucleo/usuario';

/** Ayudas para los tests: la aplicación real (rutas e interceptor) con un servidor simulado. */
export function prepararApp(): HttpTestingController {
  TestBed.configureTestingModule({
    providers: [
      provideRouter(routes, withComponentInputBinding()),
      provideHttpClient(withInterceptors([apiInterceptor])),
      provideHttpClientTesting(),
      { provide: TitleStrategy, useExisting: TituloPagina },
    ],
  });
  return TestBed.inject(HttpTestingController);
}

export function respuestaLogin(roles: Rol[], token = 'token-de-prueba') {
  return {
    token,
    caducaEn: '2026-12-28T10:30:00Z',
    usuario: { id: 'USR-003', nombre: 'Usuario de prueba', roles },
  };
}

export function iniciarSesion(servidor: HttpTestingController, roles: Rol[], token?: string): void {
  TestBed.inject(Sesion).entrar('usuario', 'clave').subscribe();
  servidor.expectOne('/api/v1/auth/login').flush(respuestaLogin(roles, token));
}

/** Error con el formato del contrato (§8). */
export function problema(codigo: string, detail: string, extra: object = {}) {
  return { codigo, detail, correlationId: 'b1e0c7d2-5a44-4f1b-8f7e-0c9a3d2e6f11', ...extra };
}
