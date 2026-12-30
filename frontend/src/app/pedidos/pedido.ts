import { Rol } from '../nucleo/usuario';

export type EstadoPedido = 'PENDIENTE_RESERVA' | 'CONFIRMADO' | 'RECHAZADO';
export type EstadoReserva = 'PENDIENTE' | 'CONFIRMADA' | 'RECHAZADA';

/** Cómo se enseña cada estado del pedido (contrato §6.1). */
export const NOMBRE_ESTADO: Record<EstadoPedido, string> = {
  PENDIENTE_RESERVA: 'Pendiente de que el almacén confirme la reserva',
  CONFIRMADO: 'Confirmado',
  RECHAZADO: 'Rechazado',
};

/** Para listas y filtros, donde el nombre completo no cabe. */
export const NOMBRE_CORTO_ESTADO: Record<EstadoPedido, string> = {
  PENDIENTE_RESERVA: 'Pendiente de reserva',
  CONFIRMADO: 'Confirmado',
  RECHAZADO: 'Rechazado',
};

/** Pedido en una lista (contrato §7.6). */
export interface ResumenPedido {
  id: string;
  clienteId: string;
  clienteNombre: string;
  estado: EstadoPedido;
  numeroLineas: number;
  fechaRegistro: string;
}

/** Entrada del historial (contrato §5 y §7.6). `estadoAnterior` es nulo en la creación. */
export interface CambioDeEstado {
  estadoAnterior: EstadoPedido | null;
  estadoNuevo: EstadoPedido;
  usuarioId: string;
  rol: Rol;
  fecha: string;
  motivo?: string;
  correlationId: string;
}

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
