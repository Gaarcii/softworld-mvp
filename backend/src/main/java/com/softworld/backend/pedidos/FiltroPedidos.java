package com.softworld.backend.pedidos;

import java.time.Instant;
import java.util.UUID;

/**
 * Filtros de la lista de pedidos (contrato §7.6). Son opcionales y se combinan: un pedido tiene que cumplir todos los
 * indicados.
 *
 * @param clienteId código público del cliente ({@code CLI-0007})
 * @param desde     {@code fechaRegistro} mínima, incluida
 * @param hasta     {@code fechaRegistro} máxima, sin incluir
 */
record FiltroPedidos(EstadoPedido estado, String clienteId, UUID idOrigen, Instant desde, Instant hasta) {
}
