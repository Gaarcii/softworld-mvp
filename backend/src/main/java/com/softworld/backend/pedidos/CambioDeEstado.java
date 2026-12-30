package com.softworld.backend.pedidos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.softworld.backend.acceso.Rol;

import java.time.Instant;
import java.util.UUID;

/**
 * Entrada del historial de un pedido (contrato §5 y §7.6).
 *
 * @param estadoAnterior nulo en la creación; el campo aparece igualmente en el JSON
 * @param usuarioId      código del usuario ({@code USR-003}), no su nombre
 * @param motivo         solo en un rechazo; con valor nulo, el campo no aparece en el JSON
 */
record CambioDeEstado(EstadoPedido estadoAnterior, EstadoPedido estadoNuevo, String usuarioId, Rol rol, Instant fecha,
                      @JsonInclude(JsonInclude.Include.NON_NULL) String motivo, UUID correlationId) {
}
