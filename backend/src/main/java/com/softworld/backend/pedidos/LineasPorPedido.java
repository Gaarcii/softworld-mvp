package com.softworld.backend.pedidos;

/**
 * Cuántas líneas tiene un pedido. Se usa en la lista, que no carga las líneas.
 */
record LineasPorPedido(Long pedidoId, long lineas) {
}
