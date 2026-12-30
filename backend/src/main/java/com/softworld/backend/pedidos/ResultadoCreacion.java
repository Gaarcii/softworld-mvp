package com.softworld.backend.pedidos;

/**
 * Pedido que se devuelve a la PWA.
 *
 * @param nuevo {@code false} si ya existía y la petición era un reenvío: se responde 200 en lugar de 201 (contrato §9.1)
 */
record ResultadoCreacion(PedidoCompleto pedido, boolean nuevo) {
}
