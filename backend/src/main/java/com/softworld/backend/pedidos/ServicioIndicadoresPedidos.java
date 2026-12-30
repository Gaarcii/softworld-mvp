package com.softworld.backend.pedidos;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lo que el módulo {@code operacion} puede saber de los pedidos: solo recuentos (ADR-001). */
@Service
public class ServicioIndicadoresPedidos {

	private final PedidoRepositorio pedidos;
	private final Clock reloj;

	ServicioIndicadoresPedidos(PedidoRepositorio pedidos, Clock reloj) {
		this.pedidos = pedidos;
		this.reloj = reloj;
	}

	/** @param retraso cuánto puede esperar un pedido pendiente antes de contar como retrasado */
	@Transactional(readOnly = true)
	public IndicadoresPedidos calcular(Duration retraso) {
		Map<EstadoPedido, Long> porEstado = new EnumMap<>(EstadoPedido.class);
		for (EstadoPedido estado : EstadoPedido.values()) {
			porEstado.put(estado, 0L);
		}
		for (PedidosPorEstado grupo : pedidos.contarPorEstado()) {
			porEstado.put(grupo.estado(), grupo.pedidos());
		}

		long conRetraso = pedidos.countByEstadoAndFechaRegistroBefore(EstadoPedido.PENDIENTE_RESERVA,
				reloj.instant().minus(retraso));
		return new IndicadoresPedidos(porEstado, pedidos.contarDuplicados(), conRetraso);
	}

}
