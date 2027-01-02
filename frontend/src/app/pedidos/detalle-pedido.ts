import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { API } from '../nucleo/api';
import { Pagina } from '../nucleo/pagina';
import { aProblema } from '../nucleo/problema';
import { SECCIONES } from '../nucleo/secciones';
import { Sesion } from '../nucleo/sesion';
import { Rol } from '../nucleo/usuario';
import { CambioDeEstado, NOMBRE_CORTO_ESTADO, NOMBRE_ESTADO, Pedido } from './pedido';
import { Producto } from './producto';

/** Quién puede consultar productos (contrato §4.3). El resto ve el pedido con los códigos, sin descripción. */
const VEN_PRODUCTOS: readonly Rol[] = ['COMERCIAL', 'ALMACEN'];

const NOMBRE_ROL: Record<Rol, string> = {
  COMERCIAL: 'Comercial',
  ALMACEN: 'Almacén',
  ADMINISTRACION: 'Administración',
  SOPORTE: 'Soporte',
  OPERACION: 'Operación',
};

/**
 * Estado y seguimiento de un pedido (HU-01, contrato §7.6).
 *
 * Solo enseña lo que acaba de responder el servidor, que es quien sabe el estado (D-10): si al actualizar falla, no
 * deja en pantalla el estado anterior como si fuera el actual (DEF-DAM-01).
 */
@Component({
  selector: 'app-detalle-pedido',
  imports: [DatePipe, RouterLink],
  templateUrl: './detalle-pedido.html',
  styleUrl: './detalle-pedido.scss',
})
export class DetallePedido {
  private readonly sesion = inject(Sesion);

  /** Código del pedido en la URL (`PED-0180`). */
  readonly id = input.required<string>();

  private readonly url = computed(() => `${API}/pedidos/${encodeURIComponent(this.id())}`);
  protected readonly pedido = httpResource<Pedido>(() => this.url());
  protected readonly historial = httpResource<CambioDeEstado[]>(() => `${this.url()}/historial`);

  /** Si falla no se avisa: el pedido se entiende igual con los códigos. */
  private readonly productos = httpResource<Pagina<Producto>>(() => {
    if (!this.pedido.hasValue() || !this.sesion.tieneAlguno(VEN_PRODUCTOS)) {
      return undefined;
    }
    const ids = this.pedido.value().lineas.map((linea) => linea.productoId);
    return { url: `${API}/productos`, params: { ids: ids.join(','), tamano: ids.length } };
  });

  protected readonly lineas = computed(() => {
    if (!this.pedido.hasValue()) {
      return [];
    }
    const productos = this.productos.hasValue() ? this.productos.value().contenido : [];
    const porId = new Map(productos.map((producto) => [producto.id, producto]));
    return this.pedido.value().lineas.map((linea) => ({
      ...linea,
      descripcion: porId.get(linea.productoId)?.descripcion,
      unidad: porId.get(linea.productoId)?.unidad,
    }));
  });

  protected readonly cargando = computed(
    () => this.pedido.isLoading() || this.historial.isLoading(),
  );
  protected readonly problema = computed(() => {
    const error = this.pedido.error() ?? this.historial.error();
    return error ? aProblema(error) : null;
  });

  protected readonly nombreEstado = NOMBRE_ESTADO;
  protected readonly nombreCorto = NOMBRE_CORTO_ESTADO;
  protected readonly nombreRol = NOMBRE_ROL;
  /** El almacén ve pedidos, pero no la ficha del cliente. */
  protected readonly puedeVerCliente = computed(() =>
    this.sesion.tieneAlguno(SECCIONES.clientes.roles),
  );

  protected actualizar(): void {
    this.pedido.reload();
    this.historial.reload();
  }
}
