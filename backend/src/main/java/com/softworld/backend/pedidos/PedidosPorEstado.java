package com.softworld.backend.pedidos;

/** Resultado de {@link PedidoRepositorio#contarPorEstado}. */
record PedidosPorEstado(EstadoPedido estado, long pedidos) {
}
