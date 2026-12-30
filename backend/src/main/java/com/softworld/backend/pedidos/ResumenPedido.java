package com.softworld.backend.pedidos;

import java.time.Instant;

/**
 * Pedido en una lista (contrato §7.6). El detalle completo es {@link PedidoCompleto}.
 */
record ResumenPedido(String id, String clienteId, String clienteNombre, EstadoPedido estado, long numeroLineas,
                     Instant fechaRegistro) {
}
