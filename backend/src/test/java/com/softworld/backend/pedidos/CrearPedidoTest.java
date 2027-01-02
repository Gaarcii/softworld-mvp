package com.softworld.backend.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación de {@code POST /pedidos} (HU-01, R4-01, REQ-03). Contrato §7.5 y §9.1, pruebas PC-01 a PC-04 y las
 * pendientes de ADR-005 para HU-01.
 *
 * <p>Los pasos siguen un orden de trabajo: pedido válido, datos no válidos, cliente y productos, stock, reenvíos,
 * peticiones simultáneas, permisos y logs.
 *
 * <p>A propósito, no lleva {@code @Transactional}: con él, el servicio se uniría a la transacción del test, y ni se vería
 * si deshace los cambios ni podrían competir dos peticiones. Por eso cada test borra lo que ha creado.
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CrearPedidoTest {

	private static final String RUTA = "/api/v1/pedidos";
	private static final String CORRELATION_ID = "b1e0c7d2-5a44-4f1b-8f7e-0c9a3d2e6f11";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	DataSource dataSource;

	private String comercial;
	private String otroComercial;
	private String cliente;
	private String tornillo;
	private String tuerca;

	@BeforeEach
	void crearDatosDeBase() {
		borrarDatos();
		comercial = insertarUsuario("comercial03");
		otroComercial = insertarUsuario("comercial04");
		cliente = insertarCliente("ACTIVO");
		tornillo = insertarProducto("ACTIVO", 50);
		tuerca = insertarProducto("ACTIVO", 5);
	}

	/** El contenedor se comparte con las demás clases de test: no se puede dejar nada dentro. */
	@AfterEach
	void borrarDatos() {
		for (String tabla : List.of("transicion", "reserva", "linea_pedido", "pedido", "producto", "cliente",
				"usuario_rol", "usuario")) {
			jdbc.update("DELETE FROM " + tabla);
		}
	}

	// --- Paso 1: pedido válido (PC-01) ---

	@Test
	void paso1_creaElPedidoPendienteDeReserva() throws Exception {
		String idOrigen = nuevoIdOrigen();

		MvcResult resultado = crear(cuerpo(idOrigen, cliente, linea(tornillo, 10), linea(tuerca, 2)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(matchesPattern("PED-\\d{4,}")))
				.andExpect(jsonPath("$.idOrigen").value(idOrigen))
				.andExpect(jsonPath("$.clienteId").value(cliente))
				.andExpect(jsonPath("$.clienteNombre").value("Talleres Ficticios"))
				.andExpect(jsonPath("$.estado").value("PENDIENTE_RESERVA"))
				.andExpect(jsonPath("$.creadoPor").value(comercial))
				.andExpect(jsonPath("$.fechaCreacionCliente").value("2026-12-18T09:14:52Z"))
				.andExpect(jsonPath("$.fechaRegistro").isNotEmpty())
				.andExpect(jsonPath("$.fechaUltimoCambio").isNotEmpty())
				.andExpect(jsonPath("$.motivo").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.version").value(0))
				.andReturn();

		assertThat(resultado.getResponse().getHeader("Location")).isEqualTo(RUTA + "/" + leer(resultado, "$.id"));
	}

	@Test
	void paso1_cadaLineaTieneSuNumeroYSuReservaPendiente() throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 2), linea(tornillo, 10)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lineas", hasSize(2)))
				.andExpect(jsonPath("$.lineas[0].numero").value(1))
				.andExpect(jsonPath("$.lineas[0].productoId").value(tuerca))
				.andExpect(jsonPath("$.lineas[0].cantidad").value(2))
				.andExpect(jsonPath("$.lineas[0].reserva.id").value(matchesPattern("RES-\\d{4,}")))
				.andExpect(jsonPath("$.lineas[0].reserva.estado").value("PENDIENTE"))
				.andExpect(jsonPath("$.lineas[1].numero").value(2))
				.andExpect(jsonPath("$.lineas[1].productoId").value(tornillo))
				.andExpect(jsonPath("$.lineas[1].cantidad").value(10))
				.andExpect(jsonPath("$.lineas[1].reserva.estado").value("PENDIENTE"));
	}

	/** ADR-005: el retenido coincide con la suma de las reservas. */
	@Test
	void paso1_retieneElStockDeCadaLinea() throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10), linea(tuerca, 2))).andExpect(status().isCreated());
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 5))).andExpect(status().isCreated());

		assertThat(retenido(tornillo)).isEqualTo(15).isEqualTo(reservado(tornillo));
		assertThat(retenido(tuerca)).isEqualTo(2).isEqualTo(reservado(tuerca));
	}

	@Test
	void paso1_anotaLaCreacionEnElHistorial() throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10))).andExpect(status().isCreated());

		Map<String, Object> transicion = jdbc.queryForMap("""
				SELECT t.estado_anterior, t.estado_nuevo, t.rol, t.correlation_id::text AS correlation_id, u.codigo AS usuario
				FROM transicion t JOIN usuario u ON u.id = t.usuario_id
				""");
		assertThat(transicion.get("estado_anterior")).isNull();
		assertThat(transicion.get("estado_nuevo")).isEqualTo("PENDIENTE_RESERVA");
		assertThat(transicion.get("rol")).isEqualTo("COMERCIAL");
		assertThat(transicion.get("usuario")).isEqualTo(comercial);
		assertThat(transicion.get("correlation_id")).isEqualTo(CORRELATION_ID);
	}

	@Test
	void paso1_laFechaDeCreacionDelClienteEsOpcional() throws Exception {
		crear("""
				{ "idOrigen": "%s", "clienteId": "%s", "lineas": [%s] }
				""".formatted(nuevoIdOrigen(), cliente, linea(tornillo, 1))).andExpect(status().isCreated());
	}

	// --- Paso 2: datos no válidos (reglas 1 a 3) ---

	@Test
	void paso2_elIdOrigenTieneQueSerUnUuid() throws Exception {
		comprobarCampoNoValido(crear(cuerpo("no-es-un-uuid", cliente, linea(tornillo, 1))), "idOrigen");
	}

	@Test
	void paso2_necesitaEntre1Y50Lineas() throws Exception {
		comprobarCampoNoValido(crear(cuerpo(nuevoIdOrigen(), cliente)), "lineas");

		String[] lineas = IntStream.rangeClosed(1, 51).mapToObj(n -> linea("PRD-9%05d".formatted(n), 1))
				.toArray(String[]::new);
		comprobarCampoNoValido(crear(cuerpo(nuevoIdOrigen(), cliente, lineas)), "lineas");
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -1, 10_000 })
	void paso2_laCantidadEstaEntre1Y9999(int cantidad) throws Exception {
		comprobarCampoNoValido(crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, cantidad))),
				"lineas[0].cantidad");
	}

	/** Si no se rechaza, el pedido se guardaría con 2 unidades sin que nadie lo sepa. */
	@Test
	void paso2_laCantidadNoAdmiteDecimales() throws Exception {
		String linea = "{ \"productoId\": \"%s\", \"cantidad\": 2.5 }".formatted(tornillo);

		comprobarError(crear(cuerpo(nuevoIdOrigen(), cliente, linea)), 400, "DATOS_NO_VALIDOS");
		comprobarQueNoSeGuardoNada();
	}

	@Test
	void paso2_noAdmiteElMismoProductoEnDosLineas() throws Exception {
		comprobarCampoNoValido(crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1), linea(tornillo, 2))),
				"lineas");
		comprobarQueNoSeGuardoNada();
	}

	// --- Paso 3: cliente y productos (reglas 6 y 7) ---

	@Test
	void paso3_elClienteTieneQueExistirYEstarActivo() throws Exception {
		comprobarError(crear(cuerpo(nuevoIdOrigen(), "CLI-9999999", linea(tornillo, 1))), 422, "CLIENTE_NO_VALIDO");
		comprobarError(crear(cuerpo(nuevoIdOrigen(), insertarCliente("INACTIVO"), linea(tornillo, 1))), 422,
				"CLIENTE_NO_VALIDO");
		comprobarQueNoSeGuardoNada();
	}

	@Test
	void paso3_cadaProductoTieneQueExistirYEstarActivo() throws Exception {
		comprobarError(crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1), linea("PRD-9999999", 1))), 422,
				"PRODUCTO_NO_VALIDO");
		comprobarError(
				crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1), linea(insertarProducto("INACTIVO", 50), 1))),
				422, "PRODUCTO_NO_VALIDO");
		comprobarQueNoSeGuardoNada();
	}

	// --- Paso 4: stock (regla 8, PC-04) ---

	@Test
	void paso4_sePuedePedirTodoLoDisponible() throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 5))).andExpect(status().isCreated());

		assertThat(retenido(tuerca)).isEqualTo(5);
	}

	/** La primera línea sí tiene stock: si se queda retenido, la transacción no es una sola. */
	@Test
	void paso4_siFaltaStockEnUnaLineaNoSeGuardaNada() throws Exception {
		comprobarError(crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10), linea(tuerca, 6))), 409,
				"STOCK_INSUFICIENTE")
				.andExpect(jsonPath("$.lineas", hasSize(1)))
				.andExpect(jsonPath("$.lineas[0].productoId").value(tuerca))
				.andExpect(jsonPath("$.lineas[0].solicitado").value(6))
				.andExpect(jsonPath("$.lineas[0].disponible").value(5));
		comprobarQueNoSeGuardoNada();
	}

	/** El comercial tiene que poder corregirlas todas a la vez, no descubrirlas de una en una. */
	@Test
	void paso4_elErrorIncluyeTodasLasLineasSinStock() throws Exception {
		comprobarError(crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 51), linea(tuerca, 6))), 409,
				"STOCK_INSUFICIENTE")
				.andExpect(jsonPath("$.lineas", hasSize(2)))
				.andExpect(jsonPath("$.lineas[*].productoId", hasItem(tornillo)))
				.andExpect(jsonPath("$.lineas[*].productoId", hasItem(tuerca)));
	}

	// --- Paso 5: reenvíos (reglas 4 y 5, PC-02) ---

	@Test
	void paso5_unReenvioDevuelveElMismoPedidoSinRepetirNada() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10), linea(tuerca, 2));
		String primera = crear(cuerpo).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		crear(cuerpo).andExpect(status().isOk()).andExpect(content().json(primera));

		assertThat(contar("pedido")).isEqualTo(1);
		assertThat(contar("transicion")).isEqualTo(1);
		assertThat(retenido(tornillo)).isEqualTo(10);
	}

	/** Regla 4 antes que la 6, la 7 y la 8: el pedido ya se aceptó, aunque después cambien los datos. */
	@Test
	void paso5_elReenvioFuncionaAunqueYaNoQuedeStockNiEsteActivoElCliente() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 5));
		crear(cuerpo).andExpect(status().isCreated());
		jdbc.update("UPDATE cliente SET estado = 'INACTIVO'");
		jdbc.update("UPDATE producto SET estado = 'INACTIVO'");

		crear(cuerpo).andExpect(status().isOk());
	}

	@Test
	void paso5_elReenvioDevuelveElEstadoActual() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10));
		crear(cuerpo).andExpect(status().isCreated());
		jdbc.update("UPDATE pedido SET estado = 'CONFIRMADO'");

		crear(cuerpo).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CONFIRMADO"));
	}

	/** Contrato §9.1: lo que cuenta es el cliente, los productos y las cantidades. El pedido guardado no cambia. */
	@Test
	void paso5_elOrdenDeLasLineasYLaFechaDelClienteNoCambianElContenido() throws Exception {
		String idOrigen = nuevoIdOrigen();
		String primera = crear(cuerpo(idOrigen, cliente, linea(tornillo, 10), linea(tuerca, 2)))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		String otroOrden = cuerpo(idOrigen, cliente, linea(tuerca, 2), linea(tornillo, 10));
		crear(otroOrden).andExpect(status().isOk()).andExpect(content().json(primera));
		crear(otroOrden.replace("2026-12-18T09:14:52Z", "2026-12-18T11:30:00Z"))
				.andExpect(status().isOk()).andExpect(content().json(primera));
	}

	@Test
	void paso5_elMismoIdOrigenConOtroContenidoEsUnError() throws Exception {
		String idOrigen = nuevoIdOrigen();
		crear(cuerpo(idOrigen, cliente, linea(tornillo, 10))).andExpect(status().isCreated());

		List<String> distintos = List.of(
				cuerpo(idOrigen, cliente, linea(tornillo, 11)),
				cuerpo(idOrigen, cliente, linea(tuerca, 1)),
				cuerpo(idOrigen, cliente, linea(tornillo, 10), linea(tuerca, 1)),
				cuerpo(idOrigen, insertarCliente("ACTIVO"), linea(tornillo, 10)));
		for (String distinto : distintos) {
			comprobarError(crear(distinto), 409, "ID_ORIGEN_REUTILIZADO");
		}
		assertThat(contar("pedido")).isEqualTo(1);
	}

	/** El error no puede llevar ningún dato del pedido, que es de otra persona. */
	@Test
	void paso5_elMismoIdOrigenDeOtroUsuarioEsUnError() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10));
		MvcResult primera = crear(cuerpo).andExpect(status().isCreated()).andReturn();

		MvcResult segunda = comprobarError(crearComo(otroComercial, "COMERCIAL", cuerpo), 409, "ID_ORIGEN_REUTILIZADO")
				.andReturn();

		assertThat(segunda.getResponse().getContentAsString()).doesNotContain(leer(primera, "$.id"), comercial);
	}

	// --- Paso 6: peticiones simultáneas (PC-03 y ADR-005) ---

	/** Con stock para un solo pedido: el envío que llega segundo es un reenvío, no una falta de stock. */
	@RepeatedTest(10)
	void paso6_dosEnviosSimultaneosDelMismoPedidoCreanUnoSolo() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 5));

		List<MvcResult> respuestas = aLaVez(cuerpo, cuerpo);

		assertThat(estados(respuestas)).containsExactlyInAnyOrder(200, 201);
		assertThat(leer(respuestas.get(0), "$.id")).isEqualTo(leer(respuestas.get(1), "$.id"));
		assertThat(contar("pedido")).isEqualTo(1);
		assertThat(contar("transicion")).isEqualTo(1);
		assertThat(retenido(tuerca)).isEqualTo(5);
	}

	@RepeatedTest(10)
	void paso6_dosPedidosSimultaneosNoRetienenMasDeLoDisponible() throws Exception {
		List<MvcResult> respuestas = aLaVez(
				cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 4)),
				cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 4)));

		assertThat(estados(respuestas)).containsExactlyInAnyOrder(201, 409);
		assertThat(contar("pedido")).isEqualTo(1);
		assertThat(retenido(tuerca)).isEqualTo(4).isEqualTo(reservado(tuerca));
	}

	/** Los mismos productos en orden contrario: si cada pedido los bloquea en su orden, se esperan el uno al otro. */
	@RepeatedTest(10)
	void paso6_dosPedidosConLosProductosEnOrdenContrarioNoSeBloquean() throws Exception {
		List<String> productos = new ArrayList<>(
				IntStream.range(0, 20).mapToObj(n -> insertarProducto("ACTIVO", 100)).toList());
		String directo = cuerpo(nuevoIdOrigen(), cliente, lineasDe(productos));
		Collections.reverse(productos);
		String inverso = cuerpo(nuevoIdOrigen(), cliente, lineasDe(productos));

		assertThat(estados(aLaVez(directo, inverso))).containsExactly(201, 201);
	}

	/** Contrato §7.1 y §8: se avisa de que se puede reintentar, y el reintento con el mismo idOrigen crea el pedido. */
	@Test
	void paso6_siElStockSigueBloqueadoRespondeQueSeReintente() throws Exception {
		String cuerpo = cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 10));

		try (Connection otra = dataSource.getConnection(); Statement sentencia = otra.createStatement()) {
			otra.setAutoCommit(false);
			sentencia.execute("SELECT 1 FROM producto FOR NO KEY UPDATE");

			comprobarError(crear(cuerpo), 503, "SERVICIO_NO_DISPONIBLE").andExpect(header().string("Retry-After", "2"));
			otra.rollback();
		}
		comprobarQueNoSeGuardoNada();

		crear(cuerpo).andExpect(status().isCreated());
	}

	// --- Paso 7: permisos (contrato §4.3, PC-12) ---

	@ParameterizedTest
	@ValueSource(strings = { "ALMACEN", "ADMINISTRACION", "SOPORTE", "OPERACION" })
	void paso7_soloElComercialPuedeCrearPedidos(String rol) throws Exception {
		comprobarError(crearComo(comercial, rol, cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1))), 403,
				"ACCESO_DENEGADO");
		comprobarQueNoSeGuardoNada();
	}

	@Test
	void paso7_sinTokenRespondeNoAutenticado() throws Exception {
		comprobarError(mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1)))), 401, "NO_AUTENTICADO");
	}

	// --- Paso 8: línea de log de cada petición (contrato §10, R4-02 y R4-06, PC-14) ---

	@Test
	void paso8_cadaEnvioEscribeUnaSolaLineaConSusCampos(CapturedOutput salida) throws Exception {
		String idOrigen = nuevoIdOrigen();
		String cuerpo = cuerpo(idOrigen, cliente, linea(tornillo, 10));
		MvcResult creado = crear(cuerpo).andReturn();
		crear(cuerpo);

		List<String> lineas = lineasDeLog(salida);
		assertThat(lineas).hasSize(2);
		Map<String, Object> creacion = JsonPath.read(lineas.get(0), "$");
		assertThat(creacion)
				.containsEntry("evento", "PEDIDO_CREADO")
				.containsEntry("nivel", "INFO")
				.containsEntry("resultado", "OK")
				.containsEntry("pedidoId", leer(creado, "$.id"))
				.containsEntry("idOrigen", idOrigen)
				.containsEntry("estadoNuevo", "PENDIENTE_RESERVA")
				.containsEntry("usuarioId", comercial)
				.containsEntry("rol", "COMERCIAL")
				.containsEntry("bytesRespuesta", creado.getResponse().getContentAsByteArray().length)
				.containsKeys("fecha", "versionCliente", "versionServidor", "duracionMs");
		assertThat(JsonPath.<String>read(lineas.get(1), "$.evento")).isEqualTo("REENVIO_ABSORBIDO");
	}

	@Test
	void paso8_losErroresLlevanSuCodigoYQuienLosProvoca(CapturedOutput salida) throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 6)));
		crear(cuerpo("no-es-un-uuid", cliente, linea(tuerca, 1)));
		crearComo(comercial, "ALMACEN", cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 1)));

		List<String> lineas = lineasDeLog(salida);
		assertThat(lineas).extracting(linea -> JsonPath.<String>read(linea, "$.evento"))
				.containsExactly("STOCK_INSUFICIENTE", "PETICION", "ACCESO_DENEGADO");
		assertThat(lineas).extracting(linea -> JsonPath.<String>read(linea, "$.resultado"))
				.containsExactly("STOCK_INSUFICIENTE", "DATOS_NO_VALIDOS", "ACCESO_DENEGADO");
		assertThat(lineas).allSatisfy(
				linea -> assertThat(JsonPath.<String>read(linea, "$.usuarioId")).isEqualTo(comercial));
	}

	@Test
	void paso8_losLogsNoLlevanDatosPersonales(CapturedOutput salida) throws Exception {
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tornillo, 1))).andExpect(status().isCreated());
		crear(cuerpo(nuevoIdOrigen(), cliente, linea(tuerca, 6))).andExpect(status().isConflict());

		assertThat(salida).doesNotContain("Talleres Ficticios", "Comercial ficticio", "comercial03");
	}

	/** Las líneas de las peticiones de {@link #crear}: todas llevan el mismo correlationId. */
	private static List<String> lineasDeLog(CapturedOutput salida) {
		return salida.getOut().lines()
				.filter(linea -> linea.contains(CORRELATION_ID))
				.toList();
	}

	// --- Ayudas: peticiones ---

	private static String nuevoIdOrigen() {
		return UUID.randomUUID().toString();
	}

	private static String linea(String producto, int cantidad) {
		return "{ \"productoId\": \"%s\", \"cantidad\": %d }".formatted(producto, cantidad);
	}

	private static String[] lineasDe(List<String> productos) {
		return productos.stream().map(producto -> linea(producto, 1)).toArray(String[]::new);
	}

	private static String cuerpo(String idOrigen, String cliente, String... lineas) {
		return """
				{ "idOrigen": "%s", "clienteId": "%s", "fechaCreacionCliente": "2026-12-18T09:14:52Z", "lineas": [%s] }
				""".formatted(idOrigen, cliente, String.join(", ", lineas));
	}

	private ResultActions crear(String cuerpo) throws Exception {
		return crearComo(comercial, "COMERCIAL", cuerpo);
	}

	private ResultActions crearComo(String usuario, String rol, String cuerpo) throws Exception {
		return mvc.perform(post(RUTA)
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-Correlation-Id", CORRELATION_ID)
				.content(cuerpo)
				.with(jwt().jwt(token -> token.subject(usuario))
						.authorities(new SimpleGrantedAuthority("ROLE_" + rol))));
	}

	/** Envía cada cuerpo desde un hilo distinto. La barrera hace que salgan todos en el mismo momento. */
	private List<MvcResult> aLaVez(String... cuerpos) throws Exception {
		CyclicBarrier salida = new CyclicBarrier(cuerpos.length);
		try (ExecutorService hilos = Executors.newFixedThreadPool(cuerpos.length)) {
			List<Future<MvcResult>> envios = new ArrayList<>();
			for (String cuerpo : cuerpos) {
				Callable<MvcResult> envio = () -> {
					salida.await(10, TimeUnit.SECONDS);
					return crear(cuerpo).andReturn();
				};
				envios.add(hilos.submit(envio));
			}

			List<MvcResult> respuestas = new ArrayList<>();
			for (Future<MvcResult> envio : envios) {
				respuestas.add(envio.get(30, TimeUnit.SECONDS));
			}
			return respuestas;
		}
	}

	private static List<Integer> estados(List<MvcResult> respuestas) {
		return respuestas.stream().map(respuesta -> respuesta.getResponse().getStatus()).collect(Collectors.toList());
	}

	private static String leer(MvcResult respuesta, String ruta) throws Exception {
		return JsonPath.read(respuesta.getResponse().getContentAsString(), ruta);
	}

	// --- Ayudas: base de datos ---

	private String insertarUsuario(String nombreUsuario) {
		return jdbc.queryForObject("""
				INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash)
				VALUES (?, 'Comercial ficticio', 'hash') RETURNING codigo
				""", String.class, nombreUsuario);
	}

	private String insertarCliente(String estado) {
		return jdbc.queryForObject("""
				INSERT INTO cliente (nombre, estado) VALUES ('Talleres Ficticios', ?) RETURNING codigo
				""", String.class, estado);
	}

	private String insertarProducto(String estado, int stock) {
		return jdbc.queryForObject("""
				INSERT INTO producto (descripcion, unidad, estado, stock_fisico)
				VALUES ('Producto ficticio', 'ud', ?, ?) RETURNING codigo
				""", String.class, estado, stock);
	}

	private int contar(String tabla) {
		return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

	private int retenido(String producto) {
		return jdbc.queryForObject("SELECT stock_retenido FROM producto WHERE codigo = ?", Integer.class, producto);
	}

	/** Suma de las líneas con reserva pendiente o confirmada. */
	private int reservado(String producto) {
		return jdbc.queryForObject("""
				SELECT coalesce(sum(l.cantidad), 0)
				FROM reserva r JOIN linea_pedido l ON l.id = r.linea_pedido_id JOIN producto p ON p.id = l.producto_id
				WHERE p.codigo = ? AND r.estado IN ('PENDIENTE', 'CONFIRMADA')
				""", Integer.class, producto);
	}

	// --- Ayudas: comprobaciones ---

	private void comprobarQueNoSeGuardoNada() {
		assertThat(contar("pedido")).isZero();
		assertThat(contar("linea_pedido")).isZero();
		assertThat(contar("reserva")).isZero();
		assertThat(contar("transicion")).isZero();
		assertThat(jdbc.queryForObject("SELECT coalesce(sum(stock_retenido), 0) FROM producto", Integer.class))
				.isZero();
	}

	private static void comprobarCampoNoValido(ResultActions respuesta, String campo) throws Exception {
		comprobarError(respuesta, 400, "DATOS_NO_VALIDOS")
				.andExpect(jsonPath("$.errores[*].campo", hasItem(campo)));
	}

	/** PC-13: todo error lleva {@code codigo}, {@code correlationId} y un {@code detail} para la persona usuaria. */
	private static ResultActions comprobarError(ResultActions respuesta, int estado, String codigo) throws Exception {
		return respuesta
				.andExpect(status().is(estado))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(header().exists("X-Correlation-Id"))
				.andExpect(jsonPath("$.codigo").value(codigo))
				.andExpect(jsonPath("$.correlationId").isNotEmpty())
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

}
