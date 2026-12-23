package com.softworld.backend.catalogo;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Cada producto de {@code GET /productos} (contrato §5 y §7.4).
 *
 * @param id            código público del producto ({@code PRD-0042}), no el id interno
 * @param stockFisico   solo para ALMACEN; con valor nulo, el campo no aparece en el JSON
 * @param stockRetenido solo para ALMACEN; con valor nulo, el campo no aparece en el JSON
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record ProductoConDisponibilidad(String id, String descripcion, String unidad, EstadoProducto estado, int disponible,
                                 Integer stockFisico, Integer stockRetenido) {
}
