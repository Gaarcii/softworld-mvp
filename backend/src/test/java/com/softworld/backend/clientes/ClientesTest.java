package com.softworld.backend.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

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
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación de la búsqueda y la ficha de cliente (REQ-01). Contrato §4.3, §5 y §7.3, PC-12 y PC-13.
 *
 * <p>Los pasos siguen un orden de trabajo: primero la ficha, que es lo más sencillo, y después la búsqueda.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class ClientesTest {

	private static final String RUTA = "/api/v1/clientes";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	// --- Paso 1: ficha ---

	@Test
	void paso1_laFichaLlevaLosDatosDeContacto() throws Exception {
		String codigo = jdbc.queryForObject("""
				INSERT INTO cliente (nombre, telefono, email)
				VALUES ('Talleres Ficticios del Norte', '600000000', 'taller@cliente.example')
				RETURNING codigo
				""", String.class);

		mvc.perform(como("COMERCIAL", get(RUTA + "/" + codigo)))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{
						  "id": "%s",
						  "nombre": "Talleres Ficticios del Norte",
						  "contacto": { "telefono": "600000000", "email": "taller@cliente.example" },
						  "estado": "ACTIVO"
						}
						""".formatted(codigo)));
	}

	@Test
	void paso1_laFichaDeUnClienteInactivoTambienSePuedeVer() throws Exception {
		String codigo = insertar("Talleres Ficticios", "INACTIVO");

		mvc.perform(como("COMERCIAL", get(RUTA + "/" + codigo)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("INACTIVO"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "CLI-9999999", "1", "no-es-un-codigo" })
	void paso1_siNoExisteRespondeClienteNoEncontrado(String codigo) throws Exception {
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA + "/" + codigo))), 404, "CLIENTE_NO_ENCONTRADO");
	}

	// --- Paso 2: búsqueda ---

	@ParameterizedTest
	@ValueSource(strings = { "ferretería", "FERRETERÍA", "tería fic", "  ferretería  " })
	void paso2_buscaPorParteDelNombreSinDistinguirMayusculas(String q) throws Exception {
		String codigo = insertar("Ferretería Ficticia", "ACTIVO");
		insertar("Talleres Inventados", "ACTIVO");

		buscar(q).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[*].id", contains(codigo)));
	}

	@Test
	void paso2_buscaPorCodigoExacto() throws Exception {
		String codigo = insertar("Ferretería Ficticia", "ACTIVO");
		insertar("Talleres Inventados", "ACTIVO");

		buscar(codigo).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[*].id", contains(codigo)));
	}

	@Test
	void paso2_unaParteDelCodigoNoVale() throws Exception {
		insertar("Ferretería Ficticia", "ACTIVO");

		buscar("CLI-").andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void paso2_losInactivosNoSalenNiPorNombreNiPorCodigo() throws Exception {
		String inactivo = insertar("Ferretería Ficticia", "INACTIVO");

		buscar("ferretería").andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
		buscar(inactivo).andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void paso2_laBusquedaNoLlevaDatosDeContacto() throws Exception {
		jdbc.update("""
				INSERT INTO cliente (nombre, telefono, email)
				VALUES ('Ferretería Ficticia', '600000000', 'ferreteria@cliente.example')
				""");

		String respuesta = buscar("ferretería").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].nombre").value("Ferretería Ficticia"))
				.andExpect(jsonPath("$.contenido[0].estado").value("ACTIVO"))
				.andReturn().getResponse().getContentAsString();

		assertThat(respuesta).doesNotContain("contacto", "600000000", "ferreteria@cliente.example");
	}

	/** En un LIKE, % y _ son comodines: si no se escapan, "%%" devuelve todos los clientes. */
	@ParameterizedTest
	@ValueSource(strings = { "%%", "__" })
	void paso2_losComodinesDeSqlSeBuscanComoTexto(String q) throws Exception {
		insertar("Ferretería Ficticia", "ACTIVO");

		buscar(q).andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void paso2_sinResultadosDevuelveUnaPaginaVacia() throws Exception {
		buscar("no existe ninguno").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(0)))
				.andExpect(jsonPath("$.totalElementos").value(0))
				.andExpect(jsonPath("$.totalPaginas").value(0));
	}

	// --- Paso 3: parámetros no válidos ---

	@ParameterizedTest
	@ValueSource(strings = { "", "a", " a ", "   " })
	void paso3_elTextoNecesitaDosCaracteresSinContarEspacios(String q) throws Exception {
		comprobarError(buscar(q), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso3_elTextoEsObligatorio() throws Exception {
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA))), 400, "PARAMETRO_NO_VALIDO");
	}

	@ParameterizedTest
	@CsvSource({ "pagina, -1", "pagina, uno", "tamano, 0", "tamano, 101" })
	void paso3_laPaginacionTieneLimites(String parametro, String valor) throws Exception {
		comprobarError(mvc.perform(como("COMERCIAL", get(RUTA).param("q", "taller").param(parametro, valor))), 400,
				"PARAMETRO_NO_VALIDO");
	}

	// --- Paso 4: paginación ---

	@Test
	void paso4_porDefectoDevuelveLaPrimeraPaginaCon20() throws Exception {
		for (int i = 0; i < 21; i++) {
			insertar("Talleres Ficticios", "ACTIVO");
		}

		buscar("talleres").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(20)))
				.andExpect(jsonPath("$.pagina").value(0))
				.andExpect(jsonPath("$.tamano").value(20))
				.andExpect(jsonPath("$.totalElementos").value(21))
				.andExpect(jsonPath("$.totalPaginas").value(2));
	}

	@Test
	void paso4_ordenaPorNombreYDespuesPorCodigo() throws Exception {
		String b1 = insertar("Talleres B", "ACTIVO");
		String b2 = insertar("Talleres B", "ACTIVO");
		String b3 = insertar("Talleres B", "ACTIVO");
		String a = insertar("Talleres A", "ACTIVO");
		// PostgreSQL escribe la fila modificada al final de la tabla: sin desempate, b1 saldría después de b3.
		jdbc.update("UPDATE cliente SET telefono = '600000000' WHERE codigo = ?", b1);

		List<String> recibidos = new ArrayList<>();
		for (int pagina = 0; pagina < 4; pagina++) {
			String respuesta = mvc
					.perform(como("COMERCIAL",
							get(RUTA).param("q", "talleres").param("tamano", "1").param("pagina", "" + pagina)))
					.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
			recibidos.addAll(JsonPath.<List<String>>read(respuesta, "$.contenido[*].id"));
		}

		assertThat(recibidos).containsExactly(a, b1, b2, b3);
	}

	// --- Paso 5: permisos (contrato §4.3) ---

	@ParameterizedTest
	@ValueSource(strings = { "COMERCIAL", "ADMINISTRACION", "SOPORTE" })
	void paso5_estosRolesPuedenBuscarYVerClientes(String rol) throws Exception {
		String codigo = insertar("Ferretería Ficticia", "ACTIVO");

		mvc.perform(como(rol, get(RUTA).param("q", "ferretería"))).andExpect(status().isOk());
		mvc.perform(como(rol, get(RUTA + "/" + codigo))).andExpect(status().isOk());
	}

	@ParameterizedTest
	@ValueSource(strings = { "ALMACEN", "OPERACION" })
	void paso5_losDemasRolesRecibenAccesoDenegado(String rol) throws Exception {
		String codigo = insertar("Ferretería Ficticia", "ACTIVO");

		comprobarError(mvc.perform(como(rol, get(RUTA).param("q", "ferretería"))), 403, "ACCESO_DENEGADO");
		comprobarError(mvc.perform(como(rol, get(RUTA + "/" + codigo))), 403, "ACCESO_DENEGADO");
	}

	@Test
	void paso5_sinTokenRespondeNoAutenticado() throws Exception {
		comprobarError(mvc.perform(get(RUTA).param("q", "ferretería")), 401, "NO_AUTENTICADO");
		comprobarError(mvc.perform(get(RUTA + "/CLI-0001")), 401, "NO_AUTENTICADO");
	}

	// --- Ayudas ---

	/** @return el código del cliente creado */
	private String insertar(String nombre, String estado) {
		return jdbc.queryForObject("INSERT INTO cliente (nombre, estado) VALUES (?, ?) RETURNING codigo", String.class,
				nombre, estado);
	}

	private ResultActions buscar(String q) throws Exception {
		return mvc.perform(como("COMERCIAL", get(RUTA).param("q", q)));
	}

	/** Token simulado: la firma, la caducidad y la lectura de los roles ya las prueba {@code SeguridadTest}. */
	private static MockHttpServletRequestBuilder como(String rol, MockHttpServletRequestBuilder peticion) {
		return peticion.with(jwt().jwt(token -> token.subject("USR-003"))
				.authorities(new SimpleGrantedAuthority("ROLE_" + rol)));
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
