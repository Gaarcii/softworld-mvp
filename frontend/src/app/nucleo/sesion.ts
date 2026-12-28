import { HttpClient } from '@angular/common/http';
import { computed, inject, Service, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { API } from './api';
import { RespuestaLogin, Rol, Usuario } from './usuario';

/**
 * Quién ha entrado y con qué token (contrato §4.1, ADR-007).
 *
 * El token vive solo en memoria: al recargar la página hay que volver a entrar. No se comprueba aquí si ha caducado,
 * porque el reloj del dispositivo puede estar mal: lo decide el servidor con un 401 (D-10).
 */
@Service()
export class Sesion {
  private readonly http = inject(HttpClient);
  private readonly datos = signal<RespuestaLogin | null>(null);

  readonly usuario = computed<Usuario | null>(() => this.datos()?.usuario ?? null);
  readonly token = computed<string | null>(() => this.datos()?.token ?? null);
  readonly iniciada = computed(() => this.datos() !== null);

  entrar(usuario: string, contrasena: string): Observable<Usuario> {
    return this.http.post<RespuestaLogin>(`${API}/auth/login`, { usuario, contrasena }).pipe(
      tap((respuesta) => this.datos.set(respuesta)),
      map((respuesta) => respuesta.usuario),
    );
  }

  cerrar(): void {
    this.datos.set(null);
  }

  tieneAlguno(roles: readonly Rol[]): boolean {
    return this.usuario()?.roles.some((rol) => roles.includes(rol)) ?? false;
  }
}
