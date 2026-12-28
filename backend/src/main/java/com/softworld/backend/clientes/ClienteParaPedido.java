package com.softworld.backend.clientes;

/**
 * Lo que el módulo {@code pedidos} necesita saber de un cliente (ADR-001). Es de uso interno: no sale por la API.
 *
 * @param id     id interno, para guardarlo en el pedido
 * @param codigo código público ({@code CLI-0007})
 */
public record ClienteParaPedido(Long id, String codigo, String nombre, boolean activo) {
}
