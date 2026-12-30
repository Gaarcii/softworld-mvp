package com.softworld.backend.operacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.softworld.backend.TestcontainersConfiguration;
import com.softworld.backend.compartido.error.ManejadorErrores;

/** Especificación de {@code GET /salud} y {@code GET /operacion/metricas} (contrato §7.8 y §4.3). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class OperacionTest {

	private static final String SALUD = "/api/v1/salud";
	private static final String METRICAS = "/api/v1/operacion/metricas";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	// --- Salud ---

	@Test
	void salud_esPublicaYDevuelveLaVersion() throws Exception {
		mvc.perform(get(SALUD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", aMapWithSize(2)))
				.andExpect(jsonPath("$.estado").value("OK"))
				// Empieza por un número: Gradle ha sustituido @version@.
				.andExpect(jsonPath("$.version").value(matchesPattern("\\d+\\.\\d+\\.\\d+.*")));
	}

	@Test
	void salud_sinBaseDeDatosResponde503SinDetalles() throws Exception {
		JdbcTemplate sinConexion = new JdbcTemplate() {
			@Override
			public <T> T queryForObject(String sql, Class<T> tipo) {
				throw new DataAccessResourceFailureException("Connection to localhost:5433 refused");
			}
		};
		MockMvc soloSalud = MockMvcBuilders
				.standaloneSetup(new ControladorOperacion(sinConexion, null, null, null, "1.0.0"))
				.setControllerAdvice(new ManejadorErrores())
				.build();

		String cuerpo = soloSalud.perform(get("/salud"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Retry-After", "2"))
				.andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"))
				.andReturn().getResponse().getContentAsString();
		assertThat(cuerpo).doesNotContain("localhost");
	}

	// --- Métricas ---

	@Test
	void metricas_cuentaLosPedidosDeCadaEstadoYLosRetrasados() throws Exception {
		insertarPedido("PENDIENTE_RESERVA", Duration.ofMinutes(31));
		insertarPedido("PENDIENTE_RESERVA", Duration.ofMinutes(29));
		insertarPedido("CONFIRMADO", Duration.ofMinutes(31));

		consultar("OPERACION")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pedidosPorEstado.PENDIENTE_RESERVA").value(2))
				.andExpect(jsonPath("$.pedidosPorEstado.CONFIRMADO").value(1))
				.andExpect(jsonPath("$.pedidosPorEstado.RECHAZADO").value(0))
				.andExpect(jsonPath("$.pedidosPendientesMasDe30Min").value(1))
				.andExpect(jsonPath("$.pedidosDuplicados").value(0))
				.andExpect(jsonPath("$.generadoEn").isNotEmpty())
				.andExpect(jsonPath("$.contandoDesde").isNotEmpty())
				.andExpect(jsonPath("$.reenviosAbsorbidos").isNumber())
				.andExpect(jsonPath("$.erroresSincronizacionUltimaHora").isNumber())
				.andExpect(jsonPath("$.errores5xxUltimaHora").isNumber());
	}

	/** Comprueba el recorrido entero: el filtro mide la petición y el contador la recibe. */
	@Test
	void metricas_unaConsultaDePedidoTieneTiempoDeRespuesta() throws Exception {
		String pedido = insertarPedido("PENDIENTE_RESERVA", Duration.ZERO);
		mvc.perform(get("/api/v1/pedidos/" + pedido).with(usuario("ALMACEN"))).andExpect(status().isOk());

		String metricas = consultar("OPERACION").andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<Integer>read(metricas, "$.latenciaP95ConsultarPedidoMs")).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "COMERCIAL", "ALMACEN", "ADMINISTRACION", "SOPORTE" })
	void metricas_soloLasVeOperacion(String rol) throws Exception {
		consultar(rol).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
	}

	@Test
	void metricas_sinTokenRespondeNoAutenticado() throws Exception {
		mvc.perform(get(METRICAS))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	// --- Ayudas ---

	private ResultActions consultar(String rol) throws Exception {
		return mvc.perform(get(METRICAS).with(usuario(rol)));
	}

	private static RequestPostProcessor usuario(String rol) {
		return jwt().jwt(token -> token.subject("USR-001")).authorities(new SimpleGrantedAuthority("ROLE_" + rol));
	}

	private String insertarPedido(String estado, Duration antiguedad) {
		Long cliente = jdbc.queryForObject("INSERT INTO cliente (nombre) VALUES ('Talleres Ficticios') RETURNING id",
				Long.class);
		Long usuario = jdbc.queryForObject("""
				INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash)
				VALUES (substr(md5(random()::text), 1, 12), 'Comercial ficticio', 'hash') RETURNING id
				""", Long.class);
		Long producto = jdbc.queryForObject("""
				INSERT INTO producto (descripcion, unidad, stock_fisico) VALUES ('Producto ficticio', 'ud', 50) RETURNING id
				""", Long.class);
		String pedido = jdbc.queryForObject("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por, fecha_registro)
				VALUES (gen_random_uuid(), ?, ?, ?::timestamptz) RETURNING codigo
				""", String.class, cliente, usuario, Instant.now().minus(antiguedad).toString());
		jdbc.update("""
				WITH linea AS (
				    INSERT INTO linea_pedido (pedido_id, numero, producto_id, cantidad)
				    VALUES ((SELECT id FROM pedido WHERE codigo = ?), 1, ?, 1) RETURNING id
				)
				INSERT INTO reserva (linea_pedido_id) SELECT id FROM linea
				""", pedido, producto);
		jdbc.update("UPDATE pedido SET estado = ? WHERE codigo = ?", estado, pedido);
		return pedido;
	}

}
