package com.softworld.backend.operacion;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.softworld.backend.compartido.registro.PeticionAtendida;

/**
 * Métricas que salen de las peticiones atendidas (contrato §7.8): errores, reenvíos y tiempos de respuesta.
 *
 * <p>Se guardan en memoria: al reiniciar empiezan de cero y no se comparten entre instancias (ADR-008).
 */
@Component
class ContadorPeticiones {

	static final String CREAR_PEDIDO = "POST /pedidos";
	static final String CONSULTAR_PEDIDO = "GET /pedidos/{id}";
	static final String SALUD = "GET /salud";

	private static final Duration VENTANA = Duration.ofHours(1);

	/** Límite de memoria. Con 12 usuarios (S-39) no se alcanza; si pasara, se pierden las más antiguas de la hora. */
	private static final int MAXIMO = 50_000;

	private record Muestra(Instant fecha, String operacion, int estadoHttp, long duracionMs) {

		boolean es(String otra) {
			return operacion.equals(otra);
		}

		boolean correcta() {
			return estadoHttp < 400;
		}

	}

	private final Clock reloj;
	private final Instant inicio;
	private final Deque<Muestra> ultimaHora = new ArrayDeque<>();
	private long reenviosAbsorbidos;

	ContadorPeticiones(Clock reloj) {
		this.reloj = reloj;
		this.inicio = reloj.instant();
	}

	@EventListener
	synchronized void anotar(PeticionAtendida peticion) {
		// Un reenvío responde 200, y un pedido nuevo 201 (contrato §9.1).
		if (peticion.operacion().equals(CREAR_PEDIDO) && peticion.estadoHttp() == 200) {
			reenviosAbsorbidos++;
		}

		// La salud no cuenta: se consulta cada pocos segundos, y una sola caída parecerían cientos de errores.
		if (peticion.operacion().equals(SALUD)) {
			return;
		}
		olvidarAntiguas();
		if (ultimaHora.size() == MAXIMO) {
			ultimaHora.removeFirst();
		}
		ultimaHora.addLast(new Muestra(reloj.instant(), peticion.operacion(), peticion.estadoHttp(),
				peticion.duracionMs()));
	}

	synchronized ResumenPeticiones resumir() {
		olvidarAntiguas();
		return new ResumenPeticiones(inicio, reenviosAbsorbidos,
				contar(muestra -> muestra.es(CREAR_PEDIDO) && esErrorDeSincronizacion(muestra.estadoHttp())),
				contar(muestra -> muestra.estadoHttp() >= 500),
				percentil95(CREAR_PEDIDO), percentil95(CONSULTAR_PEDIDO));
	}

	private void olvidarAntiguas() {
		Instant limite = reloj.instant().minus(VENTANA);
		while (!ultimaHora.isEmpty() && ultimaHora.getFirst().fecha().isBefore(limite)) {
			ultimaHora.removeFirst();
		}
	}

	private static boolean esErrorDeSincronizacion(int estadoHttp) {
		return estadoHttp == 409 || estadoHttp == 422 || estadoHttp >= 500;
	}

	private long contar(Predicate<Muestra> condicion) {
		return ultimaHora.stream().filter(condicion).count();
	}

	/**
	 * El tiempo que no superan el 95 % de las respuestas correctas. Los errores no cuentan: rechazar una petición es
	 * rápido y mejoraría el dato.
	 *
	 * @return nulo si no hay ninguna: un 0 parecería una respuesta instantánea
	 */
	private Long percentil95(String operacion) {
		long[] tiempos = ultimaHora.stream()
				.filter(muestra -> muestra.es(operacion) && muestra.correcta())
				.mapToLong(Muestra::duracionMs)
				.sorted()
				.toArray();
		if (tiempos.length == 0) {
			return null;
		}
		return tiempos[(int) Math.ceil(tiempos.length * 0.95) - 1];
	}

}
