import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

/** Hueco de una sección que aún no está hecha. Cada historia lo sustituye por su pantalla en `app.routes.ts`. */
@Component({
  selector: 'app-en-construccion',
  template: `
    <h1>{{ titulo }}</h1>
    <p>Esta pantalla todavía no está disponible.</p>
  `,
})
export class EnConstruccion {
  protected readonly titulo = inject(ActivatedRoute).snapshot.title;
}
