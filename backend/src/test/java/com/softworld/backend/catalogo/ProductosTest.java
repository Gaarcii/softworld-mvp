package com.softworld.backend.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación de la consulta de productos con su disponibilidad (HU-01, REQ-02). Contrato §4.3, §5 y §7.4.
 *
 * <p>Los pasos siguen un orden de trabajo: búsqueda por texto, stock según el rol, consulta por códigos y errores.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class ProductosTest {

	private static final String RUTA = "/api/v1/productos";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	// --- Paso 1: búsqueda por texto ---

	@ParameterizedTest
	@ValueSource(strings = { "arandela", "ARANDELA", "ela fic", "  arandela  " })
	void paso1_buscaPorParteDeLaDescripcionSinDistinguirMayusculas(String q) throws Exception {
		String codigo = insertar("Arandela Ficticia", "ACTIVO", 10, 0);
		insertar("Tornillo Inventado", "ACTIVO", 10, 0);

		buscar(q).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[*].id", contains(codigo)));
	}

	@Test
	void paso1_buscaPorCodigoExacto() throws Exception {
		String codigo = insertar("Arandela Ficticia", "ACTIVO", 10, 0);
		insertar("Tornillo Inventado", "ACTIVO", 10, 0);

		buscar(codigo).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[*].id", contains(codigo)));
	}

	@Test
	void paso1_losInactivosNoSalenNiPorDescripcionNiPorCodigo() throws Exception {
		String inactivo = insertar("Arandela Ficticia", "INACTIVO", 10, 0);

		buscar("arandela").andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
		buscar(inactivo).andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void paso1_ordenaPorDescripcionYDespuesPorCodigo() throws Exception {
		String b1 = insertar("Arandela B", "ACTIVO", 10, 0);
		String b2 = insertar("Arandela B", "ACTIVO", 10, 0);
		String a = insertar("Arandela A", "ACTIVO", 10, 0);
		// PostgreSQL escribe la fila modificada al final de la tabla: sin desempate, b1 saldría después de b2.
		jdbc.update("UPDATE producto SET stock_fisico = 20 WHERE codigo = ?", b1);

		List<String> recibidos = new ArrayList<>();
		for (int pagina = 0; pagina < 3; pagina++) {
			String respuesta = mvc
					.perform(como("COMERCIAL",
							get(RUTA).param("q", "arandela").param("tamano", "1").param("pagina", "" + pagina)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.totalElementos").value(3))
					.andReturn().getResponse().getContentAsString();
			recibidos.addAll(JsonPath.<List<String>>read(respuesta, "$.contenido[*].id"));
		}

		assertThat(recibidos).containsExactly(a, b1, b2);
	}

	// --- Paso 2: disponibilidad según el rol ---

	@Test
	void paso2_elComercialSoloVeElDisponible() throws Exception {
		String codigo = insertar("Tornillo M6 caja 100", "ACTIVO", 50, 15);

		mvc.perform(como("COMERCIAL", get(RUTA).param("q", codigo)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].id").value(codigo))
				.andExpect(jsonPath("$.contenido[0].descripcion").value("Tornillo M6 caja 100"))
				.andExpect(jsonPath("$.contenido[0].unidad").value("caja"))
				.andExpect(jsonPath("$.contenido[0].estado").value("ACTIVO"))
				.andExpect(jsonPath("$.contenido[0].disponible").value(35))
				.andExpect(jsonPath("$.contenido[0].stockFisico").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.contenido[0].stockRetenido").doesNotHaveJsonPath());
	}

	@Test
	void paso2_elAlmacenVeTambienElFisicoYElRetenido() throws Exception {
		String codigo = insertar("Tornillo M6 caja 100", "ACTIVO", 50, 15);

		mvc.perform(como("ALMACEN", get(RUTA).param("q", codigo)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].disponible").value(35))
				.andExpect(jsonPath("$.contenido[0].stockFisico").value(50))
				.andExpect(jsonPath("$.contenido[0].stockRetenido").value(15));
	}

	@Test
	void paso2_unProductoAgotadoSaleConDisponibleCero() throws Exception {
		String codigo = insertar("Tornillo M6 caja 100", "ACTIVO", 15, 15);

		buscar(codigo).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].disponible").value(0));
	}

	// --- Paso 3: consulta por códigos ---

	@Test
	void paso3_devuelveSoloLosCodigosPedidos() throws Exception {
		String b = insertar("Tuerca B", "ACTIVO", 10, 0);
		String a = insertar("Tuerca A", "ACTIVO", 10, 0);
		insertar("Tuerca C", "ACTIVO", 10, 0);

		porCodigos(b + "," + a).andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", contains(a, b)))
				.andExpect(jsonPath("$.totalElementos").value(2));
	}

	/** La PWA tiene que poder avisar de que un producto del borrador ya no se puede pedir. */
	@Test
	void paso3_porCodigoTambienSalenLosInactivos() throws Exception {
		String inactivo = insertar("Tuerca Ficticia", "INACTIVO", 10, 0);

		porCodigos(inactivo).andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", contains(inactivo)))
				.andExpect(jsonPath("$.contenido[0].estado").value("INACTIVO"));
	}

	@Test
	void paso3_losCodigosQueNoExistenSeOmiten() throws Exception {
		String codigo = insertar("Tuerca Ficticia", "ACTIVO", 10, 0);

		porCodigos(codigo + ",PRD-9999999").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", contains(codigo)));
	}

	// --- Paso 4: parámetros no válidos ---

	@Test
	void paso4_hayQueIndicarTextoOCodigosPeroNoLosDos() throws Exception {
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA))), 400, "PARAMETRO_NO_VALIDO");
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA).param("q", "tuerca").param("ids", "PRD-0001"))), 400,
				"PARAMETRO_NO_VALIDO");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "a", " a ", "   " })
	void paso4_elTextoNecesitaDosCaracteresSinContarEspacios(String q) throws Exception {
		comprobarError(buscar(q), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso4_laListaDeCodigosNoPuedeEstarVacia() throws Exception {
		comprobarError(porCodigos(""), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso4_admiteHasta100Codigos() throws Exception {
		porCodigos(String.join(",", Collections.nCopies(100, "PRD-9999999"))).andExpect(status().isOk());
		comprobarError(porCodigos(String.join(",", Collections.nCopies(101, "PRD-9999999"))), 400,
				"PARAMETRO_NO_VALIDO");
	}

	@ParameterizedTest
	@CsvSource({ "pagina, -1", "pagina, uno", "tamano, 0", "tamano, 101" })
	void paso4_laPaginacionTieneLimites(String parametro, String valor) throws Exception {
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA).param("q", "tuerca").param(parametro, valor))), 400,
				"PARAMETRO_NO_VALIDO");
	}

	// --- Paso 5: permisos (contrato §4.3) ---

	@ParameterizedTest
	@ValueSource(strings = { "COMERCIAL", "ALMACEN" })
	void paso5_estosRolesPuedenConsultarProductos(String rol) throws Exception {
		mvc.perform(como(rol, get(RUTA).param("q", "tuerca"))).andExpect(status().isOk());
	}

	@ParameterizedTest
	@ValueSource(strings = { "ADMINISTRACION", "SOPORTE", "OPERACION" })
	void paso5_losDemasRolesRecibenAccesoDenegado(String rol) throws Exception {
		comprobarError(mvc.perform(como(rol, get(RUTA).param("q", "tuerca"))), 403, "ACCESO_DENEGADO");
	}

	@Test
	void paso5_sinTokenRespondeNoAutenticado() throws Exception {
		comprobarError(mvc.perform(get(RUTA).param("q", "tuerca")), 401, "NO_AUTENTICADO");
	}

	/** Un usuario puede tener varios roles (contrato §7.2): se queda con el que más ve. */
	@Test
	void paso5_conLosDosRolesVeElStockCompleto() throws Exception {
		String codigo = insertar("Tornillo M6 caja 100", "ACTIVO", 50, 15);

		mvc.perform(get(RUTA).param("q", codigo).with(conRoles("COMERCIAL", "ALMACEN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].stockFisico").value(50));
	}

	// --- Ayudas ---

	/** @return el código del producto creado */
	private String insertar(String descripcion, String estado, int fisico, int retenido) {
		return jdbc.queryForObject("""
				INSERT INTO producto (descripcion, unidad, estado, stock_fisico, stock_retenido)
				VALUES (?, 'caja', ?, ?, ?) RETURNING codigo
				""", String.class, descripcion, estado, fisico, retenido);
	}

	private ResultActions buscar(String q) throws Exception {
		return mvc.perform(como("COMERCIAL", get(RUTA).param("q", q)));
	}

	private ResultActions porCodigos(String ids) throws Exception {
		return mvc.perform(como("COMERCIAL", get(RUTA).param("ids", ids)));
	}

	private static MockHttpServletRequestBuilder como(String rol, MockHttpServletRequestBuilder peticion) {
		return peticion.with(conRoles(rol));
	}

	/** Token simulado: la firma, la caducidad y la lectura de los roles ya las prueba {@code SeguridadTest}. */
	private static RequestPostProcessor conRoles(String... roles) {
		return jwt().jwt(token -> token.subject("USR-003"))
				.authorities(Stream.of(roles).map(rol -> new SimpleGrantedAuthority("ROLE_" + rol))
						.toArray(SimpleGrantedAuthority[]::new));
	}

	/** PC-13: todo error lleva {@code codigo}, {@code correlationId} y un {@code detail} para la persona usuaria. */
	private static ResultActions comprobarError(ResultActions respuesta, int estado, String codigo) throws Exception {
		return respuesta
				.andExpect(status().is(estado))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.codigo").value(codigo))
				.andExpect(jsonPath("$.correlationId").isNotEmpty())
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

}
