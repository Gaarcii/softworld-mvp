import { httpResource } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { API } from '../nucleo/api';
import { Configuracion } from '../nucleo/configuracion';
import { Pagina } from '../nucleo/pagina';
import { aProblema } from '../nucleo/problema';
import { Consultado, Recurso } from './consultado';

const MINIMO_CARACTERES = 2;

/**
 * Busca clientes o productos dentro del formulario de pedido y avisa del elegido.
 *
 * No usa la URL, a diferencia de la búsqueda de clientes: aquí conviven dos búsquedas y son un paso del formulario.
 */
@Component({
  selector: 'app-buscador',
  templateUrl: './buscador.html',
  styleUrl: './buscador.scss',
})
export class Buscador<T extends { id: string }> {
  private readonly consultado = inject(Consultado);
  private readonly configuracion = inject(Configuracion);

  /** Colección de la API: se busca con `GET /{recurso}?q=`. */
  readonly recurso = input.required<Recurso>();
  readonly etiqueta = input.required<string>();
  /** Texto del botón de cada resultado: «Elegir», «Añadir». */
  readonly accion = input.required<string>();
  readonly describir = input.required<(elemento: T) => { nombre: string; detalle: string }>();
  readonly elegido = output<T>();

  protected readonly texto = signal('');
  protected readonly errorTexto = signal('');
  private readonly q = signal('');
  protected readonly pagina = linkedSignal({ source: this.q, computation: () => 0 });

  protected readonly resultados = httpResource<Pagina<T>>(() =>
    this.q()
      ? { url: `${API}/${this.recurso()}`, params: { q: this.q(), pagina: this.pagina() } }
      : undefined,
  );
  protected readonly problema = computed(() => {
    const error = this.resultados.error();
    return error ? aProblema(error) : null;
  });
  /** Sin red se busca en lo ya consultado, para poder guardar el pedido en la cola (HU-06). */
  protected readonly sinRed = computed(
    () =>
      this.configuracion.colaSinConexion() &&
      ['SIN_CONEXION', 'SIN_RESPUESTA'].includes(this.problema()?.codigo ?? ''),
  );
  protected readonly elementos = computed<T[]>(() => {
    if (this.resultados.hasValue()) {
      return this.resultados.value().contenido;
    }
    return this.sinRed()
      ? (this.consultado.buscar(this.recurso(), this.q()) as unknown as T[])
      : [];
  });
  protected readonly resumen = computed(() => {
    if (this.resultados.isLoading()) {
      return 'Buscando…';
    }
    if (this.sinRed() && this.elementos().length === 0) {
      return `No has consultado antes nada que coincida con «${this.q()}».`;
    }
    if (!this.resultados.hasValue()) {
      return '';
    }
    const { totalElementos, totalPaginas, pagina } = this.resultados.value();
    if (totalElementos === 0) {
      return `Sin resultados para «${this.q()}». Prueba con otra parte del nombre o con el código completo.`;
    }
    const total = totalElementos === 1 ? '1 resultado' : `${totalElementos} resultados`;
    return totalPaginas > 1 ? `${total}. Página ${pagina + 1} de ${totalPaginas}` : total;
  });

  private readonly campo = viewChild.required<ElementRef<HTMLInputElement>>('campo');
  private readonly estado = viewChild.required<ElementRef<HTMLElement>>('estado');

  constructor() {
    effect(() => {
      if (this.resultados.hasValue()) {
        this.consultado.anotar(this.recurso(), this.resultados.value().contenido);
      }
    });
  }

  enfocar(): void {
    this.campo().nativeElement.focus();
  }

  protected buscar(evento: Event): void {
    evento.preventDefault();
    const q = this.texto().trim();
    if (q.length < MINIMO_CARACTERES) {
      this.errorTexto.set(`Escribe al menos ${MINIMO_CARACTERES} caracteres`);
      this.enfocar();
      return;
    }
    this.errorTexto.set('');
    if (q === this.q() && this.pagina() === 0) {
      this.resultados.reload(); // Nada cambia, así que la búsqueda no se repetiría sola.
      return;
    }
    this.q.set(q);
    this.pagina.set(0);
  }

  protected irAPagina(pagina: number): void {
    // Los botones desaparecen mientras carga: sin esto, el teclado perdería su sitio (R4-08).
    this.estado().nativeElement.focus();
    this.pagina.set(pagina);
  }
}
