import { HttpClient } from '@angular/common/http';
import { computed, effect, inject, linkedSignal, Service, untracked } from '@angular/core';
import { ResumenCliente } from '../clientes/cliente';
import { Almacen } from '../nucleo/almacen';
import { API } from '../nucleo/api';
import { Configuracion } from '../nucleo/configuracion';
import { Pagina } from '../nucleo/pagina';
import { Problema } from '../nucleo/problema';
import { Sesion } from '../nucleo/sesion';
import { ColaPedidos, PedidoEnCola } from './cola-pedidos';
import { aEnvio, Envio, EnvioPedidos, LineaBorrador } from './envio-pedidos';
import { Pedido } from './pedido';
import { Producto } from './producto';

/** Límites del contrato (§7.5, reglas 2 y 3). */
export const MAXIMO_LINEAS = 50;
export const MAXIMA_CANTIDAD = 9999;

/** Lo que se guarda en el dispositivo. */
interface BorradorGuardado {
  /** De quién es: en un dispositivo compartido no lo puede ver ni enviar otra persona (REQ-06). */
  usuarioId: string;
  cliente: ResumenCliente | null;
  lineas: LineaBorrador[];
  /** Un envío sin respuesta definitiva. Se guarda para que, al reabrir la app, no se cree otro pedido (INC-01). */
  envio: Envio | null;
}

interface Estado extends Omit<BorradorGuardado, 'usuarioId'> {
  usuarioId: string | undefined;
  enviando: boolean;
  problema: Problema | null;
  registrado: Pedido | null;
  /** `idOrigen` del pedido que ha pasado a la cola. */
  encolado: string | null;
  recuperado: boolean;
}

/**
 * El pedido que se está preparando y su primer envío (HU-01).
 *
 * Cada cambio se guarda en el dispositivo, así que sobrevive a un cierre inesperado (REQ-09). Si no se sabe si el pedido
 * llegó, pasa a {@link ColaPedidos}; con la cola apagada (R4-11), se queda aquí y se reenvía a mano.
 */
@Service()
export class BorradorPedido {
  private readonly http = inject(HttpClient);
  private readonly almacen = inject(Almacen);
  private readonly sesion = inject(Sesion);
  private readonly configuracion = inject(Configuracion);
  private readonly cola = inject(ColaPedidos);
  private readonly envios = inject(EnvioPedidos);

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
  readonly recuperado = computed(() => this.estado().recuperado);
  readonly registrado = computed(() => this.enCola()?.pedido ?? this.estado().registrado);
  /** El pedido recién guardado que está en la cola, con su estado de sincronización al día. */
  readonly enCola = computed<PedidoEnCola | null>(() => {
    const { encolado } = this.estado();
    return this.cola.pedidos().find((pedido) => pedido.idOrigen === encolado) ?? null;
  });
  /** Mientras no se sepa si el pedido llegó, no se puede cambiar: con otro contenido ya no sería un reenvío (§9.1). */
  readonly bloqueado = computed(() => this.estado().envio !== null);
  /** Se envió y no hubo respuesta definitiva: solo queda reenviarlo igual o descartarlo. */
  readonly sinConfirmar = computed(() => this.bloqueado() && !this.enviando());

  constructor() {
    effect(() => {
      const usuarioId = this.sesion.usuario()?.id;
      untracked(() => void this.recuperar(usuarioId));
    });
  }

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
      void this.persistir();
    }
  }

  /**
   * Trae de la cola un pedido en conflicto para corregirlo. Al guardarlo será uno nuevo, con otro `idOrigen` (§6.3).
   *
   * @returns `false` si hay otro pedido a medias, que se perdería
   */
  async corregir(pedido: PedidoEnCola): Promise<boolean> {
    const { usuarioId, cliente, lineas, envio } = this.estado();
    if (cliente || lineas.length > 0 || envio || usuarioId !== pedido.usuarioId) {
      return false;
    }
    this.estado.set({ ...vacio(usuarioId), cliente: pedido.cliente, lineas: pedido.lineas });
    this.senalar(pedido.problema);
    await this.almacen
      .escribir(
        { en: 'borradores', guardar: this.aGuardar(pedido.usuarioId) },
        { en: 'cola', borrar: pedido.idOrigen },
      )
      .catch(() => undefined);
    this.cola.olvidar(pedido.idOrigen);
    return true;
  }

  /**
   * Envía el pedido, o repite el envío pendiente con el mismo `idOrigen` para que nunca se duplique (R4-01, INC-01).
   *
   * Quien llama ya ha comprobado los datos con {@link errorDeCantidad}.
   */
  async guardar(): Promise<void> {
    const { usuarioId, cliente, lineas, envio: anterior, enviando } = this.estado();
    if (enviando || !usuarioId || !cliente || lineas.length === 0) {
      return;
    }
    const base = anterior ?? aEnvio(cliente, lineas);
    const envio: Envio = { ...base, intentos: base.intentos + 1 };
    this.cambiar({ envio, enviando: true, problema: null, recuperado: false });
    // Antes de enviar: si la app se cierra ahora, al volver se reenvía este pedido y no se crea otro.
    await this.persistir();

    // La petición lleva el token de quien haya entrado, y tiene que ser el dueño del pedido.
    if (this.sesion.usuario()?.id !== usuarioId) {
      if (this.esActual(envio)) {
        this.cambiar({ enviando: false });
      }
      return;
    }
    const resultado = await this.envios.enviar(envio);

    if (resultado.tipo === 'registrado') {
      await this.almacen.escribir({ en: 'borradores', borrar: usuarioId }).catch(() => undefined);
      if (this.esActual(envio)) {
        this.estado.set({ ...vacio(usuarioId), registrado: resultado.pedido });
      }
      return;
    }
    // Si ha entrado otra persona, el envío sigue guardado y se retoma cuando vuelva a entrar su dueño.
    if (!this.esActual(envio)) {
      return;
    }
    if (resultado.tipo === 'rechazado') {
      // El servidor no lo ha guardado: al corregirlo será un pedido nuevo, con otro idOrigen (§6.3, CONFLICTO).
      this.cambiar({ envio: null, enviando: false });
      this.senalar(resultado.problema);
      await this.persistir();
      return;
    }
    const encolado =
      this.configuracion.colaSinConexion() &&
      (await this.cola.encolar({ usuarioId, cliente, lineas, envio }, resultado.esperaMs));
    if (!this.esActual(envio)) {
      return;
    }
    if (encolado) {
      this.estado.set({ ...vacio(usuarioId), encolado: envio.peticion.idOrigen });
    } else {
      this.cambiar({ enviando: false, problema: resultado.problema });
    }
  }

  /** Al entrar, recupera lo que quedó en el dispositivo (REQ-09). */
  private async recuperar(usuarioId: string | undefined): Promise<void> {
    if (!usuarioId) {
      return;
    }
    const guardado = await this.almacen
      .leer<BorradorGuardado>('borradores', usuarioId)
      .catch(() => undefined);
    const { cliente, lineas, envio, usuarioId: actual } = this.estado();
    if (!guardado || actual !== usuarioId || cliente || lineas.length > 0 || envio) {
      return;
    }
    // La app se cerró sin saber si el pedido había llegado.
    if (guardado.envio && guardado.cliente && this.configuracion.colaSinConexion()) {
      const { cliente: suCliente, lineas: susLineas, envio: suEnvio } = guardado;
      const pedido = { usuarioId, cliente: suCliente, lineas: susLineas, envio: suEnvio };
      if (await this.cola.encolar(pedido)) {
        void this.cola.sincronizar();
        return;
      }
    }
    this.estado.set({ ...vacio(usuarioId), ...guardado, recuperado: true });
    if (!guardado.envio) {
      this.refrescarProductos();
    }
  }

  /** Enseña por qué se rechazó el pedido y señala los productos que fallan. */
  private senalar(problema: Problema | null): void {
    this.cambiar({ problema });
    if (problema?.codigo === 'STOCK_INSUFICIENTE') {
      const disponibles = new Map(problema.lineas?.map((l) => [l.productoId, l.disponible]));
      this.actualizarProductos((producto) => ({
        ...producto,
        disponible: disponibles.get(producto.id) ?? producto.disponible,
      }));
    } else if (problema?.codigo === 'PRODUCTO_NO_VALIDO') {
      this.refrescarProductos(); // El error no dice cuáles son.
    }
  }

  /** Vuelve a consultar los productos del pedido, para saber cuáles ya no se pueden pedir (§7.4, `ids`). */
  private refrescarProductos(): void {
    const { usuarioId, lineas } = this.estado();
    const ids = lineas.map((linea) => linea.producto.id);
    if (ids.length === 0) {
      return;
    }
    this.http
      .get<Pagina<Producto>>(`${API}/productos`, {
        params: { ids: ids.join(','), tamano: MAXIMO_LINEAS },
      })
      .subscribe({
        next: ({ contenido }) => {
          if (this.estado().usuarioId !== usuarioId) {
            return;
          }
          const actuales = new Map(contenido.map((producto) => [producto.id, producto]));
          this.actualizarProductos((producto) =>
            ids.includes(producto.id)
              ? (actuales.get(producto.id) ?? { ...producto, estado: 'INACTIVO' })
              : producto,
          );
        },
        // Sin esta consulta se sigue igual: quien decide es el servidor al guardar.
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
      this.cambiar({
        ...cambio(this.estado()),
        registrado: null,
        encolado: null,
        recuperado: false,
      });
      void this.persistir();
    }
  }

  private cambiar(cambio: Partial<Estado>): void {
    this.estado.update((estado) => ({ ...estado, ...cambio }));
  }

  /** Si el dispositivo no deja guardar, se sigue trabajando en memoria. */
  private async persistir(): Promise<void> {
    const { usuarioId, cliente, lineas } = this.estado();
    if (!usuarioId) {
      return;
    }
    const hayAlgo = cliente !== null || lineas.length > 0;
    await this.almacen
      .escribir(
        hayAlgo
          ? { en: 'borradores', guardar: this.aGuardar(usuarioId) }
          : { en: 'borradores', borrar: usuarioId },
      )
      .catch(() => undefined);
  }

  private aGuardar(usuarioId: string): BorradorGuardado {
    const { cliente, lineas, envio } = this.estado();
    return { usuarioId, cliente, lineas, envio };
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

function vacio(usuarioId: string | undefined): Estado {
  return {
    usuarioId,
    cliente: null,
    lineas: [],
    envio: null,
    enviando: false,
    problema: null,
    registrado: null,
    encolado: null,
    recuperado: false,
  };
}
