package com.softworld.backend.pedidos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.softworld.backend.catalogo.ProductoParaPedido;
import com.softworld.backend.clientes.ClienteParaPedido;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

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

    /**
     * Cambia los ids internos por códigos públicos (ADR-005).
     *
     * @param productos los de las líneas del pedido, en cualquier orden
     */
    static PedidoCompleto de(Pedido pedido, ClienteParaPedido cliente, List<ProductoParaPedido> productos,
                             String codigoUsuario) {
        Map<Long, String> codigoPorId = productos.stream()
                .collect(Collectors.toMap(ProductoParaPedido::id, ProductoParaPedido::codigo));

        List<Linea> lineas = pedido.getLineas().stream()
                .map(linea -> {
                    Reserva reserva = linea.getReserva();
                    return new Linea(linea.getNumero(), codigoPorId.get(linea.getProductoId()), linea.getCantidad(),
                            new ReservaDeLinea(reserva.getCodigo(), reserva.getEstado()));
                })
                .toList();

        return new PedidoCompleto(pedido.getCodigo(), pedido.getIdOrigen(), cliente.codigo(), cliente.nombre(),
                pedido.getEstado(), lineas, codigoUsuario, pedido.getFechaCreacionCliente(), pedido.getFechaRegistro(),
                pedido.getFechaUltimoCambio(), pedido.getMotivo(), pedido.getVersion());
    }

}
