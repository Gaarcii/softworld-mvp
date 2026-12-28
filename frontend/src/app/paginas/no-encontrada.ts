import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-no-encontrada',
  imports: [RouterLink],
  template: `
    <h1>No encontramos esta página</h1>
    <p>Comprueba la dirección o <a routerLink="/">vuelve al inicio</a>.</p>
  `,
})
export class NoEncontrada {}
