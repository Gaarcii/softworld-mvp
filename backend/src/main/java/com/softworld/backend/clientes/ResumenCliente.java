package com.softworld.backend.clientes;

/**
 * Cada cliente de la búsqueda, {@code GET /clientes} (contrato §7.3). Sin datos de contacto: solo van en la ficha.
 *
 * @param id código público del cliente ({@code CLI-0007}), no el id interno
 */
record ResumenCliente(String id, String nombre, EstadoCliente estado) {
}
