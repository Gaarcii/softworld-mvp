import { Component } from '@angular/core';

@Component({
  selector: 'app-sin-permiso',
  template: `
    <div class="escena">
      <div class="ilustracion" data-estado="RECHAZADO">
        <img src="ilustraciones/almacen.svg" alt="" width="278" height="269" />
        <span class="sello"></span>
      </div>
      <h1>No tienes acceso a esta página</h1>
      <p class="entradilla">
        Tu usuario no tiene permiso para verla. Elige otra sección del menú o, si crees que es un
        error, contacta con administración.
      </p>
    </div>
  `,
})
export class SinPermiso {}
