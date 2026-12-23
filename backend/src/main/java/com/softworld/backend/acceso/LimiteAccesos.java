package com.softworld.backend.acceso;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.softworld.backend.compartido.error.DemasiadasPeticiones;

/**
 * Límite de 5 accesos fallidos por cuenta en 15 minutos (contrato §4.4, S-35). Vive en memoria (ADR-006): se pierde al
 * reiniciar y solo vale con una instancia.
 */
@Component
class LimiteAccesos {

	static final int MAXIMO = 5;
	static final Duration VENTANA = Duration.ofMinutes(15);

	private final Map<String, Deque<Instant>> intentos = new HashMap<>();
	private final Clock reloj;

	LimiteAccesos(Clock reloj) {
		this.reloj = reloj;
	}

	/**
	 * Cuenta un intento antes de comprobar la contraseña. Si se contara después, muchas peticiones a la vez pasarían el
	 * control antes de que se anotara el primer fallo.
	 *
	 * @throws DemasiadasPeticiones si la cuenta ya ha agotado sus intentos
	 */
	synchronized void anotarIntento(String nombreUsuario) {
		Instant ahora = reloj.instant();
		olvidarCaducados(ahora);

		Deque<Instant> anteriores = intentos.computeIfAbsent(nombreUsuario, nombre -> new ArrayDeque<>());
		if (anteriores.size() >= MAXIMO) {
			Duration espera = Duration.between(ahora, anteriores.peekFirst().plus(VENTANA));
			throw new DemasiadasPeticiones("Has superado el número de intentos. Espera unos minutos y vuelve a probar.",
					espera);
		}
		anteriores.addLast(ahora);
	}

	/** Tras un acceso correcto, la cuenta empieza de cero. */
	synchronized void olvidar(String nombreUsuario) {
		intentos.remove(nombreUsuario);
	}

	/** Se revisan todas las cuentas para que los nombres inventados no se acumulen en memoria. */
	private void olvidarCaducados(Instant ahora) {
		Instant limite = ahora.minus(VENTANA);
		intentos.values().removeIf(instantes -> {
			while (!instantes.isEmpty() && !instantes.peekFirst().isAfter(limite)) {
				instantes.removeFirst();
			}
			return instantes.isEmpty();
		});
	}

}
