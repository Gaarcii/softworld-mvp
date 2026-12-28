package com.softworld.backend.catalogo;

/**
 * Lo que el módulo {@code pedidos} necesita saber de un producto (ADR-001). Es de uso interno: no sale por la API.
 *
 * <p>No incluye el disponible: podría cambiar antes de retenerlo, así que lo comprueba {@link ServicioProductos#retener}.
 *
 * @param id     id interno, para guardarlo en la línea
 * @param codigo código público ({@code PRD-0042})
 */
public record ProductoParaPedido(Long id, String codigo, boolean activo) {
}
