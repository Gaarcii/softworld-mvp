import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  untracked,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { API } from '../nucleo/api';
import { Pagina } from '../nucleo/pagina';
import { aProblema } from '../nucleo/problema';
import { ColaPedidos } from './cola-pedidos';
import { EstadoPedido, NOMBRE_CORTO_ESTADO, ResumenPedido } from './pedido';
import { PedidosEnDispositivo } from './pedidos-en-dispositivo';

/**
 * Lista de pedidos (HU-01, contrato §7.6). Un comercial solo recibe los suyos: lo decide el servidor.
 *
 * Los filtros viven en la URL (`/pedidos?estado=CONFIRMADO&pagina=1`), como en la búsqueda de clientes.
 */
@Component({
  selector: 'app-lista-pedidos',
  imports: [DatePipe, PedidosEnDispositivo, RouterLink],
  templateUrl: './lista-pedidos.html',
  styleUrl: './lista-pedidos.scss',
})
export class ListaPedidos {
  private readonly router = inject(Router);

  /** Parámetros de la URL. */
  readonly estado = input(undefined, { transform: aEstado });
  readonly clienteId = input<string>();
  readonly pagina = input(0, { transform: aNumeroDePagina });

  protected readonly nombreEstado = NOMBRE_CORTO_ESTADO;
  protected readonly estados = Object.keys(NOMBRE_CORTO_ESTADO) as EstadoPedido[];

  protected readonly pedidos = httpResource<Pagina<ResumenPedido>>(() => {
    const estado = this.estado();
    const clienteId = this.clienteId();
    return {
      url: `${API}/pedidos`,
      params: {
        ...(estado && { estado }),
        ...(clienteId && { clienteId }),
        pagina: this.pagina(),
      },
    };
  });

  protected readonly resumen = computed(() => {
    if (this.pedidos.isLoading()) {
      return 'Cargando pedidos…';
    }
    if (!this.pedidos.hasValue()) {
      return '';
    }
    const { totalElementos, totalPaginas, pagina } = this.pedidos.value();
    if (totalElementos === 0) {
      return this.estado() || this.clienteId()
        ? 'No hay pedidos con estos filtros.'
        : 'Todavía no hay pedidos.';
    }
    const total = totalElementos === 1 ? '1 pedido' : `${totalElementos} pedidos`;
    return totalPaginas > 1 ? `${total}. Página ${pagina + 1} de ${totalPaginas}` : total;
  });
  protected readonly problema = computed(() => {
    const error = this.pedidos.error();
    return error ? aProblema(error) : null;
  });

  private readonly textoResumen = viewChild.required<ElementRef<HTMLElement>>('textoResumen');

  constructor() {
    // Un pedido que acaba de llegar al servidor tiene que aparecer en la lista.
    const cola = inject(ColaPedidos);
    const enviados = computed(() => cola.pedidos().length - cola.sinSincronizar().length);
    let antes = enviados();
    effect(() => {
      const ahora = enviados();
      if (ahora > antes) {
        untracked(() => this.pedidos.reload());
      }
      antes = ahora;
    });
  }

  protected filtrarPorEstado(estado: string): void {
    this.ir({ estado: estado || undefined, clienteId: this.clienteId() });
  }

  protected quitarCliente(): void {
    this.enfocarResumen();
    this.ir({ estado: this.estado() });
  }

  protected irAPagina(pagina: number): void {
    this.enfocarResumen();
    this.ir({ estado: this.estado(), clienteId: this.clienteId(), pagina });
  }

  private ir(queryParams: Record<string, string | number | undefined>): void {
    void this.router.navigate(['/pedidos'], { queryParams });
  }

  /** El botón pulsado desaparece: sin esto, el teclado perdería su sitio (R4-08). */
  private enfocarResumen(): void {
    this.textoResumen().nativeElement.focus();
  }
}

/** La URL se puede escribir a mano: un estado que no existe cuenta como sin filtro. */
function aEstado(valor: unknown): EstadoPedido | undefined {
  return typeof valor === 'string' && Object.hasOwn(NOMBRE_CORTO_ESTADO, valor)
    ? (valor as EstadoPedido)
    : undefined;
}

function aNumeroDePagina(valor: unknown): number {
  const pagina = Number(valor ?? 0);
  return Number.isInteger(pagina) && pagina > 0 ? pagina : 0;
}
