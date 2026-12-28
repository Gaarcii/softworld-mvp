import { inject } from '@angular/core';
import { CanActivateFn, RedirectFunction, Router } from '@angular/router';
import { LISTA_SECCIONES, Seccion } from './secciones';
import { Sesion } from './sesion';

/** Sin sesión, lleva al acceso y recuerda la página pedida. */
export const exigeSesion: CanActivateFn = (_ruta, estado) => {
  if (inject(Sesion).iniciada()) {
    return true;
  }
  const volver = estado.url === '/' ? undefined : estado.url;
  return inject(Router).createUrlTree(['/acceso'], { queryParams: { volver } });
};

/** Quien ya ha entrado no necesita ver el acceso. */
export const exigeSinSesion: CanActivateFn = () =>
  !inject(Sesion).iniciada() || inject(Router).createUrlTree(['/']);

export function exigeRol(seccion: Seccion): CanActivateFn {
  return () =>
    inject(Sesion).tieneAlguno(seccion.roles) || inject(Router).createUrlTree(['/sin-permiso']);
}

/** Página de inicio: la primera sección que puede ver el usuario. */
export const redirigeAInicio: RedirectFunction = () => {
  const sesion = inject(Sesion);
  if (!sesion.iniciada()) {
    return '/acceso';
  }
  const inicio = LISTA_SECCIONES.find((seccion) => sesion.tieneAlguno(seccion.roles));
  return inicio ? `/${inicio.ruta}` : '/sin-permiso';
};
