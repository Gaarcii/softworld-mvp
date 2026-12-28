package com.softworld.backend.pedidos;

/**
 * Elemento de {@code lineas[]} en el error {@code STOCK_INSUFICIENTE} (contrato §7.5).
 *
 * @param productoId código público del producto ({@code PRD-0051})
 */
record LineaSinStock(String productoId, int solicitado, int disponible) {
}
