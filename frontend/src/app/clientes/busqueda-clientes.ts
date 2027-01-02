import { httpResource } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { API } from '../nucleo/api';
import { Pagina } from '../nucleo/pagina';
import { aProblema } from '../nucleo/problema';
import { Consultado } from '../pedidos/consultado';
import { ResumenCliente } from './cliente';

const MINIMO_CARACTERES = 2;

/**
 * Búsqueda de clientes (REQ-01, contrato §7.3).
 *
 * La búsqueda vive en la URL (`/clientes?q=talleres&pagina=1`): así se conserva al volver de una ficha, al usar el botón
 * «atrás» y al entrar de nuevo si caduca la sesión.
 */
@Component({
  selector: 'app-busqueda-clientes',
  imports: [RouterLink],
  templateUrl: './busqueda-clientes.html',
  styleUrl: './busqueda-clientes.scss',
})
export class BusquedaClientes {
  private readonly router = inject(Router);

  /** Parámetros de la URL. */
  readonly q = input<string>();
  readonly pagina = input(0, { transform: aNumeroDePagina });

  protected readonly texto = linkedSignal(() => this.q() ?? '');
  protected readonly errorTexto = signal('');

  /** Se repite sola cuando cambia la URL, y cancela la petición anterior si aún no ha respondido. */
  protected readonly clientes = httpResource<Pagina<ResumenCliente>>(() => {
    const q = this.q();
    return q ? { url: `${API}/clientes`, params: { q, pagina: this.pagina() } } : undefined;
  });

  protected readonly resumen = computed(() => {
    if (this.clientes.isLoading()) {
      return 'Buscando…';
    }
    if (!this.clientes.hasValue()) {
      return '';
    }
    const { totalElementos, totalPaginas, pagina } = this.clientes.value();
    if (totalElementos === 0) {
      return `No hay clientes activos que coincidan con «${this.q()}». Prueba con otra parte del nombre o con el código completo.`;
    }
    const total = totalElementos === 1 ? '1 cliente' : `${totalElementos} clientes`;
    return totalPaginas > 1 ? `${total}. Página ${pagina + 1} de ${totalPaginas}` : total;
  });
  protected readonly problema = computed(() => {
    const error = this.clientes.error();
    return error ? aProblema(error) : null;
  });

  private readonly campo = viewChild.required<ElementRef<HTMLInputElement>>('campo');
  private readonly estado = viewChild.required<ElementRef<HTMLElement>>('estado');

  constructor() {
    // Un cliente visto aquí también se puede elegir después sin red (HU-06).
    const consultado = inject(Consultado);
    effect(() => {
      if (this.clientes.hasValue()) {
        consultado.anotar('clientes', this.clientes.value().contenido);
      }
    });
  }

  protected buscar(evento: Event): void {
    evento.preventDefault();
    const q = this.texto().trim();
    if (q.length < MINIMO_CARACTERES) {
      this.errorTexto.set(`Escribe al menos ${MINIMO_CARACTERES} caracteres`);
      this.campo().nativeElement.focus();
      return;
    }
    this.errorTexto.set('');
    if (q === this.q() && this.pagina() === 0) {
      this.clientes.reload(); // La URL no cambia, así que la búsqueda no se repetiría sola.
      return;
    }
    void this.router.navigate(['/clientes'], { queryParams: { q } });
  }

  protected irAPagina(pagina: number): void {
    // Los botones desaparecen mientras carga: sin esto, el teclado perdería su sitio (R4-08).
    this.estado().nativeElement.focus();
    void this.router.navigate(['/clientes'], { queryParams: { q: this.q(), pagina } });
  }
}

/** La URL se puede escribir a mano: lo que no sea una página válida cuenta como la primera. */
function aNumeroDePagina(valor: unknown): number {
  const pagina = Number(valor ?? 0);
  return Number.isInteger(pagina) && pagina > 0 ? pagina : 0;
}
