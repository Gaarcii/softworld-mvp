import { inject, Service } from '@angular/core';
import { ResumenCliente } from '../clientes/cliente';
import { Sesion } from '../nucleo/sesion';
import { Producto } from './producto';

export type Recurso = 'clientes' | 'productos';
type Elemento = ResumenCliente | Producto;

/**
 * Clientes y productos vistos en esta sesión, para poder hacer un pedido sin red (HU-06, contrato §6.3).
 *
 * Vive en memoria: sin red no se puede volver a entrar tras recargar, así que guardarlo no serviría de nada.
 */
@Service()
export class Consultado {
  private readonly sesion = inject(Sesion);
  private usuarioId?: string;
  private vistos = nuevo();

  anotar(recurso: Recurso, elementos: readonly { id: string }[]): void {
    const vistos = this.deQuienHaEntrado()[recurso];
    for (const elemento of elementos) {
      vistos.set(elemento.id, elemento as Elemento);
    }
  }

  /** Con el mismo criterio que la API (§7.3 y §7.4): parte del nombre o código exacto. */
  buscar(recurso: Recurso, q: string): Elemento[] {
    const texto = q.toLowerCase();
    return [...this.deQuienHaEntrado()[recurso].values()].filter(
      (elemento) =>
        elemento.id.toLowerCase() === texto || nombreDe(elemento).toLowerCase().includes(texto),
    );
  }

  private deQuienHaEntrado() {
    const usuarioId = this.sesion.usuario()?.id;
    if (usuarioId !== this.usuarioId) {
      this.usuarioId = usuarioId;
      this.vistos = nuevo();
    }
    return this.vistos;
  }
}

function nuevo(): Record<Recurso, Map<string, Elemento>> {
  return { clientes: new Map(), productos: new Map() };
}

function nombreDe(elemento: Elemento): string {
  return 'nombre' in elemento ? elemento.nombre : elemento.descripcion;
}
