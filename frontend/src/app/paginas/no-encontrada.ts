import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-no-encontrada',
  imports: [RouterLink],
  template: `
    <div class="escena">
      <div class="ilustracion">
        <img src="ilustraciones/caja-abierta.svg" alt="" width="257" height="212" />
      </div>
      <h1>No encontramos esta página</h1>
      <p class="entradilla">Comprueba la dirección o <a routerLink="/">vuelve al inicio</a>.</p>
    </div>
  `,
})
export class NoEncontrada {}
