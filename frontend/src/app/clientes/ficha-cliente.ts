import { httpResource } from '@angular/common/http';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { API } from '../nucleo/api';
import { aProblema } from '../nucleo/problema';
import { FichaCliente as Ficha } from './cliente';

/** Ficha de un cliente, con sus datos de contacto (REQ-01, contrato §7.3). */
@Component({
  selector: 'app-ficha-cliente',
  imports: [RouterLink],
  templateUrl: './ficha-cliente.html',
  styleUrl: './ficha-cliente.scss',
})
export class FichaCliente {
  /** Código del cliente en la URL (`CLI-0007`). */
  readonly id = input.required<string>();

  protected readonly cliente = httpResource<Ficha>(
    () => `${API}/clientes/${encodeURIComponent(this.id())}`,
  );
  protected readonly problema = computed(() => {
    const error = this.cliente.error();
    return error ? aProblema(error) : null;
  });
}
