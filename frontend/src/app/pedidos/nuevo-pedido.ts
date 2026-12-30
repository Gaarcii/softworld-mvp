import { DatePipe } from '@angular/common';
import {
  afterNextRender,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  signal,
  viewChild,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { ResumenCliente } from '../clientes/cliente';
import { BorradorPedido, errorDeCantidad, MAXIMO_LINEAS } from './borrador-pedido';
import { Buscador } from './buscador';
import { PedidoEnCola } from './cola-pedidos';
import { LineaBorrador } from './envio-pedidos';
import { NOMBRE_ESTADO } from './pedido';
import { Producto } from './producto';

/** Crear un pedido (HU-01, contrato §7.5): cliente, productos con su disponibilidad y envío. */
@Component({
  selector: 'app-nuevo-pedido',
  imports: [Buscador, DatePipe, RouterLink],
  templateUrl: './nuevo-pedido.html',
  styleUrl: './nuevo-pedido.scss',
})
export class NuevoPedido {
  protected readonly borrador = inject(BorradorPedido);
  private readonly injector = inject(Injector);
  private readonly pagina = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly nombreEstado = NOMBRE_ESTADO;
  /** Los errores de los campos salen al intentar guardar, no mientras se escribe. */
  protected readonly revisado = signal(false);
  protected readonly avisoLineas = signal('');
  protected readonly errorCliente = computed(() =>
    this.revisado() && !this.borrador.cliente() ? 'Elige un cliente' : '',
  );
  protected readonly errorLineas = computed(() =>
    this.revisado() && this.borrador.lineas().length === 0 ? 'Añade al menos un producto' : '',
  );

  /** Cambia cuando el pedido se registra, pasa a la cola o entra en conflicto, pero no con cada reintento. */
  private readonly resultado = computed(
    () => this.borrador.registrado()?.id ?? this.borrador.enCola()?.sincronizacion,
  );

  private readonly buscadorClientes = viewChild<Buscador<ResumenCliente>>('clientes');
  private readonly buscadorProductos = viewChild<Buscador<Producto>>('productos');

  constructor() {
    // Al guardar, el formulario desaparece y el foco va al resultado para que se lea (R4-08).
    effect(() => {
      if (this.resultado()) {
        this.trasPintar(() => this.enfocar('resultado'));
      }
    });
  }

  protected readonly describirCliente = (cliente: ResumenCliente) => ({
    nombre: cliente.nombre,
    detalle: cliente.id,
  });

  protected readonly describirProducto = (producto: Producto) => ({
    nombre: producto.descripcion,
    detalle: `${producto.id} · ${textoDisponible(producto)}`,
  });

  protected elegirCliente(cliente: ResumenCliente): void {
    this.borrador.elegirCliente(cliente);
    this.trasPintar(() => this.buscadorProductos()?.enfocar());
  }

  protected cambiarCliente(): void {
    this.borrador.elegirCliente(null);
    this.trasPintar(() => this.buscadorClientes()?.enfocar());
  }

  protected anadir(producto: Producto): void {
    this.borrador.anadir(producto);
    if (this.borrador.lineas().some((linea) => linea.producto.id === producto.id)) {
      this.avisoLineas.set('');
      this.trasPintar(() => this.enfocar(`cantidad-${producto.id}`));
    } else {
      this.avisoLineas.set(`Un pedido tiene como máximo ${MAXIMO_LINEAS} productos.`);
    }
  }

  protected quitar({ producto }: LineaBorrador): void {
    this.borrador.quitar(producto.id);
    this.avisoLineas.set(`${producto.descripcion} se ha quitado del pedido.`);
    this.trasPintar(() => this.enfocar('titulo-lineas'));
  }

  protected errorDe(linea: LineaBorrador): string {
    if (linea.producto.estado === 'INACTIVO') {
      return 'Este producto ya no se puede pedir. Quítalo del pedido';
    }
    return this.revisado() ? errorDeCantidad(linea.cantidad) : '';
  }

  /** Solo avisa: la disponibilidad puede haber cambiado y quien decide es el servidor (contrato §7.4). */
  protected avisoDe({ producto, cantidad }: LineaBorrador): string {
    return !errorDeCantidad(cantidad) && Number(cantidad) > producto.disponible
      ? `No hay suficiente: ${textoDisponible(producto).toLowerCase()}`
      : '';
  }

  protected readonly disponible = textoDisponible;

  protected guardar(): void {
    this.avisoLineas.set('');
    // Un pedido sin confirmar se reenvía tal cual: ya se revisó la primera vez.
    if (!this.borrador.bloqueado()) {
      this.revisado.set(true);
      if (!this.borrador.cliente()) {
        this.buscadorClientes()?.enfocar();
        return;
      }
      if (this.borrador.lineas().length === 0) {
        this.buscadorProductos()?.enfocar();
        return;
      }
      const erronea = this.borrador.lineas().find((linea) => this.errorDe(linea));
      if (erronea) {
        this.enfocar(`cantidad-${erronea.producto.id}`);
        return;
      }
      this.revisado.set(false);
    }
    void this.borrador.guardar();
  }

  protected async corregir(pedido: PedidoEnCola): Promise<void> {
    await this.borrador.corregir(pedido);
    this.trasPintar(() => this.enfocar('titulo-lineas'));
  }

  protected empezarOtro(): void {
    this.borrador.vaciar();
    this.revisado.set(false);
    this.trasPintar(() => this.buscadorClientes()?.enfocar());
  }

  private trasPintar(accion: () => void): void {
    afterNextRender(accion, { injector: this.injector });
  }

  private enfocar(id: string): void {
    const elemento = this.pagina.nativeElement.querySelector<HTMLElement>(`#${id}`);
    elemento?.focus();
    if (elemento instanceof HTMLInputElement) {
      elemento.select(); // Para que lo que se escriba sustituya a la cantidad y no se junte con ella.
    }
  }
}

function textoDisponible({ disponible, unidad }: Producto): string {
  return disponible > 0 ? `Disponible: ${disponible} ${unidad}` : 'Sin stock';
}
