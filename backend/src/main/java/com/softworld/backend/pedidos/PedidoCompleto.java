package com.softworld.backend.pedidos;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Pedido tal como lo devuelve la API (contrato §5 y §7.5). Todos los identificadores son códigos públicos, no ids
 * internos.
 *
 * @param creadoPor código del usuario ({@code USR-003}), no su nombre
 * @param motivo    solo si está rechazado; con valor nulo, el campo no aparece en el JSON
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record PedidoCompleto(String id, UUID idOrigen, String clienteId, String clienteNombre, EstadoPedido estado,
                      List<Linea> lineas, String creadoPor, Instant fechaCreacionCliente, Instant fechaRegistro,
                      Instant fechaUltimoCambio, String motivo, int version) {

    record Linea(int numero, String productoId, int cantidad, ReservaDeLinea reserva) {
    }

    record ReservaDeLinea(String id, EstadoReserva estado) {
    }

}
