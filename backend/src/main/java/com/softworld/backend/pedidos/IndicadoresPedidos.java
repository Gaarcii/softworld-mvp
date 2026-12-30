package com.softworld.backend.pedidos;

import java.util.Map;

/**
 * Situación de los pedidos para las métricas (contrato §7.8).
 *
 * @param porEstado todos los estados, también los que no tienen ningún pedido
 * @param duplicados pedidos que comparten {@code idOrigen} con otro (K2). Tiene que ser 0
 * @param pendientesConRetraso pedidos que llevan esperando al almacén más del tiempo indicado
 */
public record IndicadoresPedidos(Map<EstadoPedido, Long> porEstado, long duplicados, long pendientesConRetraso) {
}
