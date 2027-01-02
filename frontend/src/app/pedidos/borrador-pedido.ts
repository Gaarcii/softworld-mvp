import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { computed, inject, linkedSignal, Service } from '@angular/core';
import { ResumenCliente } from '../clientes/cliente';
import { API } from '../nucleo/api';
import { Pagina } from '../nucleo/pagina';
import { aProblema, Problema } from '../nucleo/problema';
import { Sesion } from '../nucleo/sesion';
import { Pedido, PeticionPedido } from './pedido';
import { Producto } from './producto';

/** Límites del contrato (§7.5, reglas 2 y 3). */
export const MAXIMO_LINEAS = 50;
export const MAXIMA_CANTIDAD = 9999;

/** Respuestas con las que el servidor descarta el pedido. Con cualquier otro fallo no se sabe si llegó (§6.3 y §9.3). */
const RECHAZO_DEFINITIVO = [400, 403, 404, 409, 422];

export interface LineaBorrador {
  producto: Producto;
  /** Lo que se ha escrito, tal cual: se convierte y se valida al guardar. */
  cantidad: string;
}

/** Un pedido ya enviado y sin respuesta definitiva. Todos sus intentos son idénticos (§9.1). */
interface Envio {
  peticion: PeticionPedido;
  correlationId: string;
  intentos: number;
}

interface Estado {
  /** De quién es el borrador: en un dispositivo compartido no lo puede ver ni enviar otra persona (REQ-06). */
  usuarioId: string | undefined;
  cliente: ResumenCliente | null;
  lineas: LineaBorrador[];
  envio: Envio | null;
  enviando: boolean;
  problema: Problema | null;
  registrado: Pedido | null;
}

/**
 * El pedido que se está preparando y su envío (HU-01).
 *
 * Es un servicio y no parte de la pantalla para que sobreviva al cambiar de página y al volver a entrar si caduca la
 * sesión. Vive en memoria: guardarlo en IndexedDB (REQ-09) y la cola sin conexión (HU-06) se añaden aquí.
 */
@Service()
export class BorradorPedido {
  private readonly http = inject(HttpClient);
  private readonly sesion = inject(Sesion);

  private readonly estado = linkedSignal<string | undefined, Estado>({
    source: () => this.sesion.usuario()?.id,
    computation: (usuarioId, previo) => {
      const esSuyo = usuarioId === undefined || previo?.value.usuarioId === usuarioId;
      return previo && esSuyo ? previo.value : vacio(usuarioId);
    },
  });

  readonly cliente = computed(() => this.estado().cliente);
  readonly lineas = computed(() => this.estado().lineas);
  readonly enviando = computed(() => this.estado().enviando);
  readonly problema = computed(() => this.estado().problema);
  readonly registrado = computed(() => this.estado().registrado);
  /** Mientras no se sepa si el pedido llegó, no se puede cambiar: con otro contenido ya no sería un reenvío (§9.1). */
  readonly bloqueado = computed(() => this.estado().envio !== null);
  /** Se envió y no hubo respuesta definitiva: solo queda reenviarlo igual o descartarlo. */
  readonly sinConfirmar = computed(() => this.bloqueado() && !this.enviando());

  elegirCliente(cliente: ResumenCliente | null): void {
    this.editar(() => ({ cliente }));
  }

  /** Si el producto ya estaba, no lo repite (§7.5, regla 2). */
  anadir(producto: Producto): void {
    this.editar(({ lineas }) =>
      lineas.length >= MAXIMO_LINEAS || lineas.some((linea) => linea.producto.id === producto.id)
        ? {}
        : { lineas: [...lineas, { producto, cantidad: '1' }] },
    );
  }

  cambiarCantidad(productoId: string, cantidad: string): void {
    this.editar(({ lineas }) => ({
      lineas: lineas.map((linea) =>
        linea.producto.id === productoId ? { ...linea, cantidad } : linea,
      ),
    }));
  }

  quitar(productoId: string): void {
    this.editar(({ lineas }) => ({
      lineas: lineas.filter((linea) => linea.producto.id !== productoId),
    }));
  }

  /** Olvida el pedido, también el que no se sabe si llegó. */
  vaciar(): void {
    if (!this.enviando()) {
      this.estado.set(vacio(this.estado().usuarioId));
    }
  }

  /**
   * Envía el pedido, o repite el envío pendiente con el mismo `idOrigen` para que nunca se duplique (R4-01, INC-01).
   *
   * Quien llama ya ha comprobado los datos con {@link errorDeCantidad}.
   */
  guardar(): void {
    const { cliente, lineas, envio: pendiente, enviando } = this.estado();
    if (enviando || !cliente || lineas.length === 0) {
      return;
    }
    const envio: Envio = pendiente
      ? { ...pendiente, intentos: pendiente.intentos + 1 }
      : { peticion: aPeticion(cliente, lineas), correlationId: crypto.randomUUID(), intentos: 1 };
    this.cambiar({ envio, enviando: true, problema: null });

    this.http
      .post<Pedido>(`${API}/pedidos`, envio.peticion, {
        headers: { 'X-Correlation-Id': envio.correlationId, 'X-Intento': `${envio.intentos}` },
      })
      .subscribe({
        next: (pedido) => {
          if (this.esActual(envio)) {
            this.estado.set({ ...vacio(this.estado().usuarioId), registrado: pedido });
          }
        },
        error: (error: unknown) => {
          if (this.esActual(envio)) {
            this.fallar(error);
          }
        },
      });
  }

  private fallar(error: unknown): void {
    const problema = aProblema(error);
    const definitivo =
      error instanceof HttpErrorResponse && RECHAZO_DEFINITIVO.includes(error.status);
    if (!definitivo) {
      this.cambiar({ enviando: false, problema });
      return;
    }
    // El servidor no lo ha guardado: al corregirlo será un pedido nuevo, con otro idOrigen (§6.3, CONFLICTO).
    this.cambiar({ envio: null, enviando: false, problema });
    if (problema.codigo === 'STOCK_INSUFICIENTE') {
      const disponibles = new Map(problema.lineas?.map((l) => [l.productoId, l.disponible]));
      this.actualizarProductos((producto) => ({
        ...producto,
        disponible: disponibles.get(producto.id) ?? producto.disponible,
      }));
    } else if (problema.codigo === 'PRODUCTO_NO_VALIDO') {
      this.marcarInactivos();
    }
  }

  /** El error no dice qué productos fallan: se consultan para poder señalarlos (§7.4, `ids`). */
  private marcarInactivos(): void {
    const ids = this.lineas().map((linea) => linea.producto.id);
    this.http
      .get<Pagina<Producto>>(`${API}/productos`, {
        params: { ids: ids.join(','), tamano: MAXIMO_LINEAS },
      })
      .subscribe({
        next: ({ contenido }) => {
          const actuales = new Map(contenido.map((producto) => [producto.id, producto]));
          this.actualizarProductos((producto) =>
            ids.includes(producto.id)
              ? (actuales.get(producto.id) ?? { ...producto, estado: 'INACTIVO' })
              : producto,
          );
        },
        // Sin esta consulta queda el mensaje general, que ya explica qué hacer.
        error: () => undefined,
      });
  }

  private actualizarProductos(cambio: (producto: Producto) => Producto): void {
    this.cambiar({
      lineas: this.lineas().map((linea) => ({ ...linea, producto: cambio(linea.producto) })),
    });
  }

  /** Una respuesta que llega cuando ya ha entrado otra persona no puede tocar su borrador. */
  private esActual(envio: Envio): boolean {
    return this.estado().envio?.peticion.idOrigen === envio.peticion.idOrigen;
  }

  private editar(cambio: (estado: Estado) => Partial<Estado>): void {
    if (!this.bloqueado()) {
      this.cambiar({ ...cambio(this.estado()), registrado: null });
    }
  }

  private cambiar(cambio: Partial<Estado>): void {
    this.estado.update((estado) => ({ ...estado, ...cambio }));
  }
}

/** Mensaje si la cantidad no cumple el contrato (§7.5, regla 3), o cadena vacía si es correcta. */
export function errorDeCantidad(cantidad: string): string {
  const texto = cantidad.trim();
  const valor = Number(texto);
  return /^\d+$/.test(texto) && valor >= 1 && valor <= MAXIMA_CANTIDAD
    ? ''
    : 'Escribe un número entero entre 1 y 9999';
}

function aPeticion(cliente: ResumenCliente, lineas: LineaBorrador[]): PeticionPedido {
  return {
    idOrigen: crypto.randomUUID(),
    clienteId: cliente.id,
    fechaCreacionCliente: new Date().toISOString(),
    lineas: lineas.map(({ producto, cantidad }) => ({
      productoId: producto.id,
      cantidad: Number(cantidad),
    })),
  };
}

function vacio(usuarioId: string | undefined): Estado {
  return {
    usuarioId,
    cliente: null,
    lineas: [],
    envio: null,
    enviando: false,
    problema: null,
    registrado: null,
  };
}
