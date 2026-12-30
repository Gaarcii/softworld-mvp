package com.softworld.backend.pedidos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Reglas del pedido que no necesitan base de datos (HU-01, contrato §6, D-03). */
class PedidoTest {

	private static final Instant AHORA = Instant.parse("2026-12-18T09:15:01Z");

	private final Pedido pedido = new Pedido(UUID.randomUUID(), 7L, 3L, null, AHORA);

	@Test
	void unPedidoNuevoNacePendienteDeReserva() {
		assertThat(pedido.getEstado()).isEqualTo(EstadoPedido.PENDIENTE_RESERVA);
		assertThat(pedido.getMotivo()).isNull();
		assertThat(pedido.getFechaUltimoCambio()).isEqualTo(pedido.getFechaRegistro()).isEqualTo(AHORA);
	}

	@Test
	void numeraLasLineasDesdeUnoEnElOrdenEnQueSeAnaden() {
		pedido.anadirLinea(51L, 2);
		pedido.anadirLinea(42L, 10);

		assertThat(pedido.getLineas()).extracting(LineaPedido::getNumero).containsExactly(1, 2);
		assertThat(pedido.getLineas()).extracting(LineaPedido::getProductoId).containsExactly(51L, 42L);
		assertThat(pedido.getLineas()).extracting(LineaPedido::getCantidad).containsExactly(2, 10);
	}

	@Test
	void cadaLineaNaceConSuReservaPendiente() {
		pedido.anadirLinea(42L, 10);

		assertThat(pedido.getLineas().getFirst().getReserva().getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
	}

}
