import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

/** Hueco de una sección que aún no está hecha. Cada historia lo sustituye por su pantalla en `app.routes.ts`. */
@Component({
  selector: 'app-en-construccion',
  template: `
    <div class="escena">
      <div class="ilustracion" data-estado="PENDIENTE">
        <img src="ilustraciones/almacen.svg" alt="" width="278" height="269" />
        <span class="sello"></span>
      </div>
      <h1>{{ titulo }}</h1>
      <p class="entradilla">Esta pantalla todavía no está disponible.</p>
    </div>
  `,
})
export class EnConstruccion {
  protected readonly titulo = inject(ActivatedRoute).snapshot.title;
}
