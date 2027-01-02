/** Producto con su disponibilidad (contrato §7.4). `disponible` es orientativo: decide el servidor al crear el pedido. */
export interface Producto {
  id: string;
  descripcion: string;
  unidad: string;
  estado: 'ACTIVO' | 'INACTIVO';
  disponible: number;
}
