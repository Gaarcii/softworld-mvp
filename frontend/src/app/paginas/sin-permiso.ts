import { Component } from '@angular/core';

@Component({
  selector: 'app-sin-permiso',
  template: `
    <h1>No tienes acceso a esta página</h1>
    <p>
      Tu usuario no tiene permiso para verla. Elige otra sección del menú o, si crees que es un
      error, contacta con administración.
    </p>
  `,
})
export class SinPermiso {}
