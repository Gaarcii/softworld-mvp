package com.softworld.backend.operacion;

import java.time.Instant;
import java.util.Map;

import com.softworld.backend.pedidos.EstadoPedido;

/**
 * Respuesta de {@code GET /operacion/metricas} (contrato §7.8).
 *
 * @param contandoDesde último arranque del servicio, cuando se pusieron a cero los contadores
 * @param latenciaP95CrearPedidoMs nula si no se ha creado ningún pedido en la última hora
 * @param latenciaP95ConsultarPedidoMs nula si no se ha consultado ninguno en la última hora
 */
record Metricas(Instant generadoEn, Instant contandoDesde, Map<EstadoPedido, Long> pedidosPorEstado,
		long pedidosDuplicados, long reenviosAbsorbidos, long pedidosPendientesMasDe30Min,
		long erroresSincronizacionUltimaHora, long errores5xxUltimaHora, Long latenciaP95CrearPedidoMs,
		Long latenciaP95ConsultarPedidoMs) {
}
