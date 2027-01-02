package com.softworld.backend.operacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.softworld.backend.compartido.registro.PeticionAtendida;

/** Especificación de las métricas que salen de las peticiones (contrato §7.8). */
class ContadorPeticionesTest {

	private static final Instant ARRANQUE = Instant.parse("2026-12-30T10:00:00Z");

	private final RelojDePrueba reloj = new RelojDePrueba();
	private final ContadorPeticiones contador = new ContadorPeticiones(reloj);

	@Test
	void sinPeticionesNoHayErroresNiTiempos() {
		assertThat(contador.resumir()).isEqualTo(new ResumenPeticiones(ARRANQUE, 0, 0, 0, null, null));
	}

	/** Un pedido nuevo responde 201 y un reenvío 200. */
	@Test
	void soloLosReenviosCuentanComoAbsorbidos() {
		atender("POST /pedidos", 201, 10);
		atender("POST /pedidos", 200, 10);
		atender("POST /pedidos", 200, 10);
		atender("POST /auth/login", 200, 10);

		assertThat(contador.resumir().reenviosAbsorbidos()).isEqualTo(2);
	}

	@Test
	void losErroresDeSincronizacionSonSoloLosDeCrearPedidos() {
		for (int estado : new int[] { 409, 422, 500, 503, 400, 401, 403, 429 }) {
			atender("POST /pedidos", estado, 10);
		}
		atender("GET /pedidos/{id}", 503, 10);

		assertThat(contador.resumir().erroresSincronizacion()).isEqualTo(4);
		assertThat(contador.resumir().errores5xx()).isEqualTo(3);
	}

	@Test
	void unaCaidaVistaDesdeLaSaludNoCuentaComoError() {
		atender("GET /salud", 503, 10);

		assertThat(contador.resumir().errores5xx()).isZero();
	}

	@Test
	void losErroresYLosTiemposSonDeLaUltimaHoraYLosReenviosNo() {
		atender("POST /pedidos", 200, 10);
		atender("POST /pedidos", 503, 10);

		reloj.avanzar(Duration.ofMinutes(60));
		assertThat(contador.resumir().errores5xx()).isEqualTo(1);

		reloj.avanzar(Duration.ofSeconds(1));
		assertThat(contador.resumir()).isEqualTo(new ResumenPeticiones(ARRANQUE, 1, 0, 0, null, null));
	}

	@Test
	void elPercentil95DejaFueraElCincoPorCientoMasLento() {
		for (int ms = 100; ms >= 1; ms--) {
			atender("GET /pedidos/{id}", 200, ms);
		}
		atender("POST /pedidos", 201, 420);

		assertThat(contador.resumir().latenciaP95ConsultarPedidoMs()).isEqualTo(95);
		assertThat(contador.resumir().latenciaP95CrearPedidoMs()).isEqualTo(420);
	}

	@Test
	void losTiemposDeLosErroresNoCuentan() {
		atender("POST /pedidos", 201, 420);
		atender("POST /pedidos", 409, 3000);

		assertThat(contador.resumir().latenciaP95CrearPedidoMs()).isEqualTo(420);
	}

	private void atender(String operacion, int estado, long ms) {
		contador.anotar(new PeticionAtendida(operacion, estado, ms));
	}

	private static class RelojDePrueba extends Clock {

		private Instant ahora = ARRANQUE;

		void avanzar(Duration tiempo) {
			ahora = ahora.plus(tiempo);
		}

		@Override
		public Instant instant() {
			return ahora;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zona) {
			return this;
		}

	}

}
