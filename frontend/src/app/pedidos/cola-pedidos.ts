import { computed, DestroyRef, effect, inject, Service, signal, untracked } from '@angular/core';
import { ResumenCliente } from '../clientes/cliente';
import { Almacen } from '../nucleo/almacen';
import { Problema } from '../nucleo/problema';
import { Sesion } from '../nucleo/sesion';
import { Envio, EnvioPedidos, LineaBorrador } from './envio-pedidos';
import { Pedido } from './pedido';

/** Reintentos automáticos (contrato §9.3, S-38). */
const ESPERAS_MS = [2_000, 4_000, 8_000];

/** Fallos que afectarían igual al resto de la cola: no merece la pena seguir probando. */
const SIN_SERVIDOR = ['SIN_CONEXION', 'SIN_RESPUESTA', 'NO_AUTENTICADO', 'DEMASIADAS_PETICIONES'];

/** Estado de sincronización (contrato §6.3). Solo existe en la PWA: no es el estado del pedido (D-02). */
export type Sincronizacion = 'PENDIENTE' | 'COMPLETADO' | 'CONFLICTO';

export interface PedidoEnCola {
  idOrigen: string;
  usuarioId: string;
  cliente: ResumenCliente;
  lineas: LineaBorrador[];
  envio: Envio;
  sincronizacion: Sincronizacion;
  problema: Problema | null;
  /** Solo si está `COMPLETADO`. */
  pedido: Pedido | null;
}

/**
 * Pedidos guardados en el dispositivo que aún no se sabe si han llegado al servidor (HU-06, contrato §6.3 y §9.3).
 *
 * Se envían solos, siempre con el mismo `idOrigen`: a los 2, 4 y 8 segundos, al recuperar la conexión, al volver a la
 * app y al entrar. Los completados se borran del dispositivo y solo se enseñan hasta cerrar la sesión.
 */
@Service()
export class ColaPedidos {
  private readonly almacen = inject(Almacen);
  private readonly sesion = inject(Sesion);
  private readonly envios = inject(EnvioPedidos);

  private readonly lista = signal<PedidoEnCola[]>([]);
  readonly pedidos = this.lista.asReadonly();
  readonly pendientes = computed(() =>
    this.lista().filter((pedido) => pedido.sincronizacion === 'PENDIENTE'),
  );
  readonly sinSincronizar = computed(() =>
    this.lista().filter((pedido) => pedido.sincronizacion !== 'COMPLETADO'),
  );
  readonly sincronizando = signal(false);

  private temporizador?: ReturnType<typeof setTimeout>;
  private repetir = false;

  constructor() {
    effect(() => {
      const usuarioId = this.sesion.usuario()?.id;
      untracked(() => void this.cargar(usuarioId));
    });

    const alVolver = () => {
      if (document.visibilityState === 'visible') {
        void this.sincronizar();
      }
    };
    window.addEventListener('online', alVolver);
    document.addEventListener('visibilitychange', alVolver);
    inject(DestroyRef).onDestroy(() => {
      window.removeEventListener('online', alVolver);
      document.removeEventListener('visibilitychange', alVolver);
      clearTimeout(this.temporizador);
    });
  }

  /**
   * Pasa el borrador a la cola, en una sola operación: nunca queda en los dos sitios ni en ninguno.
   *
   * @returns `false` si el dispositivo no lo puede guardar; entonces el borrador sigue como estaba
   */
  async encolar(
    pedido: Pick<PedidoEnCola, 'usuarioId' | 'cliente' | 'lineas' | 'envio'>,
    esperaMs = 0,
  ): Promise<boolean> {
    const nuevo: PedidoEnCola = {
      ...pedido,
      idOrigen: pedido.envio.peticion.idOrigen,
      sincronizacion: 'PENDIENTE',
      problema: null,
      pedido: null,
    };
    try {
      await this.almacen.escribir(
        { en: 'cola', guardar: nuevo },
        { en: 'borradores', borrar: pedido.usuarioId },
      );
    } catch {
      return false;
    }
    // Pide al navegador que no borre estos datos si le falta espacio. Si no lo concede, la cola funciona igual.
    void navigator.storage?.persist?.().catch(() => false);
    if (this.esDeQuienHaEntrado(nuevo)) {
      this.lista.update((lista) => [
        ...lista.filter((otro) => otro.idOrigen !== nuevo.idOrigen),
        nuevo,
      ]);
      this.programar(0, esperaMs);
    }
    return true;
  }

  /** Envía todo lo pendiente. `ronda` cuenta los reintentos automáticos ya hechos. */
  async sincronizar(ronda = 0): Promise<void> {
    clearTimeout(this.temporizador);
    if (this.sincronizando()) {
      this.repetir = true;
      return;
    }
    if (this.pendientes().length === 0) {
      return;
    }
    let esperaMs = 0;
    this.sincronizando.set(true);
    try {
      do {
        this.repetir = false;
        esperaMs = await this.enviarPendientes();
      } while (this.repetir);
    } finally {
      this.sincronizando.set(false);
    }
    this.programar(ronda, esperaMs);
  }

  async quitar(idOrigen: string): Promise<void> {
    await this.almacen.escribir({ en: 'cola', borrar: idOrigen });
    this.olvidar(idOrigen);
  }

  /** Lo quita solo de la pantalla: quien llama ya lo ha borrado del dispositivo. */
  olvidar(idOrigen: string): void {
    this.lista.update((lista) => lista.filter((pedido) => pedido.idOrigen !== idOrigen));
  }

  private async cargar(usuarioId: string | undefined): Promise<void> {
    clearTimeout(this.temporizador);
    this.lista.set([]);
    if (!usuarioId) {
      return;
    }
    const guardados = await this.almacen.leerTodos<PedidoEnCola>('cola').catch(() => []);
    if (this.sesion.usuario()?.id !== usuarioId) {
      return;
    }
    const suyos = guardados.filter((pedido) => pedido.usuarioId === usuarioId);
    this.lista.update((lista) => [
      ...suyos.filter((suyo) => !lista.some((pedido) => pedido.idOrigen === suyo.idOrigen)),
      ...lista,
    ]);
    await this.sincronizar();
  }

  /** @returns cuánto pide esperar el servidor antes del siguiente intento, en milisegundos */
  private async enviarPendientes(): Promise<number> {
    let esperaMs = 0;
    for (const { idOrigen } of this.pendientes()) {
      const pedido = await this.prepararIntento(idOrigen);
      // Justo antes de enviar: la petición lleva el token de quien haya entrado, y tiene que ser el dueño del pedido.
      if (!pedido || !this.esDeQuienHaEntrado(pedido)) {
        continue;
      }
      const resultado = await this.envios.enviar(pedido.envio);
      switch (resultado.tipo) {
        case 'registrado':
          await this.almacen.escribir({ en: 'cola', borrar: idOrigen }).catch(() => undefined);
          this.actualizar({
            ...pedido,
            sincronizacion: 'COMPLETADO',
            problema: null,
            pedido: resultado.pedido,
          });
          break;
        case 'rechazado': {
          const conflicto: PedidoEnCola = {
            ...pedido,
            sincronizacion: 'CONFLICTO',
            problema: resultado.problema,
          };
          await this.almacen.escribir({ en: 'cola', guardar: conflicto }).catch(() => undefined);
          this.actualizar(conflicto);
          break;
        }
        case 'sin-confirmar':
          this.actualizar({ ...pedido, problema: resultado.problema });
          esperaMs = Math.max(esperaMs, resultado.esperaMs);
          if (SIN_SERVIDOR.includes(resultado.problema.codigo)) {
            return esperaMs;
          }
      }
    }
    return esperaMs;
  }

  /** Cuenta el intento y comprueba que el pedido sigue en el dispositivo: se puede haber quitado en otra pestaña. */
  private async prepararIntento(idOrigen: string): Promise<PedidoEnCola | undefined> {
    const actual = this.lista().find((pedido) => pedido.idOrigen === idOrigen);
    if (!actual) {
      return undefined;
    }
    const pedido = {
      ...actual,
      envio: { ...actual.envio, intentos: actual.envio.intentos + 1 },
    };
    try {
      const guardado = await this.almacen.leer<PedidoEnCola>('cola', idOrigen);
      if (guardado?.sincronizacion !== 'PENDIENTE') {
        this.olvidar(idOrigen);
        return undefined;
      }
      await this.almacen.escribir({ en: 'cola', guardar: pedido });
    } catch {
      // El dispositivo falla, pero el pedido está en memoria: es mejor enviarlo que perderlo.
    }
    return pedido;
  }

  private programar(ronda: number, esperaMs: number): void {
    clearTimeout(this.temporizador);
    if (this.pendientes().length > 0 && ronda < ESPERAS_MS.length) {
      this.temporizador = setTimeout(
        () => void this.sincronizar(ronda + 1),
        Math.max(ESPERAS_MS[ronda], esperaMs),
      );
    }
  }

  private actualizar(pedido: PedidoEnCola): void {
    this.lista.update((lista) =>
      lista.map((otro) => (otro.idOrigen === pedido.idOrigen ? pedido : otro)),
    );
  }

  private esDeQuienHaEntrado(pedido: PedidoEnCola): boolean {
    return this.sesion.usuario()?.id === pedido.usuarioId;
  }
}
