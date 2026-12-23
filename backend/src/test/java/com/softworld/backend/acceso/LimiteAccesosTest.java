package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.softworld.backend.compartido.error.DemasiadasPeticiones;

/** Límite de 5 accesos fallidos en 15 minutos (contrato §4.4, ADR-006), con un reloj que avanza a mano. */
class LimiteAccesosTest {

	private final RelojManual reloj = new RelojManual();
	private final LimiteAccesos limite = new LimiteAccesos(reloj);

	@BeforeEach
	void cincoIntentosSeguidos() {
		for (int i = 0; i < 5; i++) {
			limite.anotarIntento("comercial01");
		}
	}

	@Test
	void elSextoIntentoSeRechazaYDiceCuantoEsperar() {
		reloj.avanzar(Duration.ofMinutes(5));

		DemasiadasPeticiones error = catchThrowableOfType(DemasiadasPeticiones.class,
				() -> limite.anotarIntento("comercial01"));

		assertThat(error.getSegundosDeEspera()).isEqualTo(10 * 60);
	}

	@Test
	void alCumplirseLaEsperaSePuedeVolverAIntentar() {
		reloj.avanzar(Duration.ofMinutes(15).minusSeconds(1));
		assertThatExceptionOfType(DemasiadasPeticiones.class).isThrownBy(() -> limite.anotarIntento("comercial01"));

		reloj.avanzar(Duration.ofSeconds(1));
		assertThatNoException().isThrownBy(() -> limite.anotarIntento("comercial01"));
	}

	@Test
	void losIntentosRechazadosNoAlarganLaEspera() {
		reloj.avanzar(Duration.ofMinutes(10));
		assertThatExceptionOfType(DemasiadasPeticiones.class).isThrownBy(() -> limite.anotarIntento("comercial01"));

		reloj.avanzar(Duration.ofMinutes(5));
		assertThatNoException().isThrownBy(() -> limite.anotarIntento("comercial01"));
	}

	@Test
	void cadaCuentaTieneSuPropioContador() {
		assertThatNoException().isThrownBy(() -> limite.anotarIntento("comercial02"));
	}

	@Test
	void unAccesoCorrectoPoneElContadorACero() {
		limite.olvidar("comercial01");

		assertThatNoException().isThrownBy(() -> limite.anotarIntento("comercial01"));
	}

	private static class RelojManual extends Clock {

		private Instant ahora = Instant.parse("2026-12-19T09:00:00Z");

		void avanzar(Duration duracion) {
			ahora = ahora.plus(duracion);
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
