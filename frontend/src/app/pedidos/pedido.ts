export type EstadoPedido = 'PENDIENTE_RESERVA' | 'CONFIRMADO' | 'RECHAZADO';
export type EstadoReserva = 'PENDIENTE' | 'CONFIRMADA' | 'RECHAZADA';

/** Cómo se enseña cada estado del pedido (contrato §6.1). */
export const NOMBRE_ESTADO: Record<EstadoPedido, string> = {
  PENDIENTE_RESERVA: 'Pendiente de que el almacén confirme la reserva',
  CONFIRMADO: 'Confirmado',
  RECHAZADO: 'Rechazado',
};

export interface LineaPedido {
  numero: number;
  productoId: string;
  cantidad: number;
  reserva: { id: string; estado: EstadoReserva };
}

/** Pedido completo (contrato §5 y §7.5). */
export interface Pedido {
  id: string;
  idOrigen: string;
  clienteId: string;
  clienteNombre: string;
  estado: EstadoPedido;
  lineas: LineaPedido[];
  creadoPor: string;
  fechaCreacionCliente?: string;
  fechaRegistro: string;
  fechaUltimoCambio: string;
  motivo?: string;
  version: number;
}

/** Cuerpo de `POST /pedidos` (contrato §7.5). */
export interface PeticionPedido {
  idOrigen: string;
  clienteId: string;
  fechaCreacionCliente: string;
  lineas: { productoId: string; cantidad: number }[];
}
