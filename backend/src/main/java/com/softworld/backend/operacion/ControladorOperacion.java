package com.softworld.backend.operacion;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.softworld.backend.pedidos.IndicadoresPedidos;
import com.softworld.backend.pedidos.ServicioIndicadoresPedidos;

/** Salud y métricas del servicio (contrato §7.8). */
@RestController
class ControladorOperacion {

	/** Criterio de salud de la UT3 (S-33). */
	private static final Duration ESPERA_MAXIMA_DEL_ALMACEN = Duration.ofMinutes(30);

	private final JdbcTemplate jdbc;
	private final ServicioIndicadoresPedidos pedidos;
	private final ContadorPeticiones peticiones;
	private final Clock reloj;
	private final String version;

	ControladorOperacion(JdbcTemplate jdbc, ServicioIndicadoresPedidos pedidos, ContadorPeticiones peticiones,
			Clock reloj, @Value("${softworld.version}") String version) {
		this.jdbc = jdbc;
		this.pedidos = pedidos;
		this.peticiones = peticiones;
		this.reloj = reloj;
		this.version = version;
	}

	/** Pública. Si la base de datos no responde, la excepción acaba en un 503, como en cualquier otra operación. */
	@GetMapping("/salud")
	Salud consultarSalud() {
		jdbc.queryForObject("SELECT 1", Integer.class);
		return new Salud("OK", version);
	}

	@GetMapping("/operacion/metricas")
	@PreAuthorize("hasRole('OPERACION')")
	Metricas consultarMetricas() {
		IndicadoresPedidos deLosPedidos = pedidos.calcular(ESPERA_MAXIMA_DEL_ALMACEN);
		ResumenPeticiones deLasPeticiones = peticiones.resumir();

		return new Metricas(reloj.instant(), deLasPeticiones.inicio(), deLosPedidos.porEstado(),
				deLosPedidos.duplicados(), deLasPeticiones.reenviosAbsorbidos(), deLosPedidos.pendientesConRetraso(),
				deLasPeticiones.erroresSincronizacion(), deLasPeticiones.errores5xx(),
				deLasPeticiones.latenciaP95CrearPedidoMs(), deLasPeticiones.latenciaP95ConsultarPedidoMs());
	}

}
