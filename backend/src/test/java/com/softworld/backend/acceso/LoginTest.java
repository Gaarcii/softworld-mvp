package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.softworld.backend.TestcontainersConfiguration;

import jakarta.persistence.EntityManager;

/**
 * Login y usuario actual (REQ-06, contrato §7.2). Cada test usa su propio usuario, porque el contador de fallos está en
 * memoria y no se deshace al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class LoginTest {

	private static final String CONTRASENA = "una-contraseña-de-prueba";

	@Autowired
	MockMvc mvc;

	@Autowired
	EntityManager em;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	JwtDecoder jwtDecoder;

	// --- Acceso correcto ---

	@Test
	void devuelveElTokenYElUsuarioConSusRoles() throws Exception {
		Usuario usuario = crearUsuario("login01", Rol.COMERCIAL);

		String respuesta = entrar("login01", CONTRASENA)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario.id").value(usuario.getCodigo()))
				.andExpect(jsonPath("$.usuario.nombre").value("Nombre de login01"))
				.andExpect(jsonPath("$.usuario.roles", contains("COMERCIAL")))
				.andReturn().getResponse().getContentAsString();

		Jwt token = jwtDecoder.decode(JsonPath.read(respuesta, "$.token"));
		assertThat(token.getSubject()).isEqualTo(usuario.getCodigo());
		assertThat(token.getClaimAsStringList("roles")).containsExactly("COMERCIAL");
		assertThat(token.getClaims()).containsOnlyKeys("sub", "roles", "iat", "exp");
		assertThat(Duration.between(token.getIssuedAt(), token.getExpiresAt())).isEqualTo(Duration.ofMinutes(30));
		assertThat(Instant.parse(JsonPath.read(respuesta, "$.caducaEn"))).isEqualTo(token.getExpiresAt());
	}

	@Test
	void elNombreDeUsuarioNoDistingueMayusculas() throws Exception {
		crearUsuario("login02", Rol.COMERCIAL);

		entrar(" Login02 ", CONTRASENA).andExpect(status().isOk());
	}

	@Test
	void conElTokenDelLoginSeConsultaElUsuarioActual() throws Exception {
		Usuario usuario = crearUsuario("login03", Rol.ALMACEN, Rol.SOPORTE);
		String token = JsonPath.read(entrar("login03", CONTRASENA).andReturn().getResponse().getContentAsString(),
				"$.token");

		mvc.perform(get("/api/v1/auth/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(usuario.getCodigo()))
				.andExpect(jsonPath("$.nombre").value("Nombre de login03"))
				.andExpect(jsonPath("$.roles", containsInAnyOrder("ALMACEN", "SOPORTE")));
	}

	@Test
	void sinTokenNoSePuedeConsultarElUsuarioActual() throws Exception {
		comprobarError(mvc.perform(get("/api/v1/auth/yo")), 401, "NO_AUTENTICADO");
	}

	// --- Credenciales incorrectas: la respuesta no dice qué ha fallado ---

	@Test
	void contrasenaIncorrectaUsuarioInexistenteEInactivoRespondenLoMismo() throws Exception {
		crearUsuario("login04", Rol.COMERCIAL);
		crearUsuario("login05", Rol.COMERCIAL);
		em.createNativeQuery("UPDATE usuario SET activo = false WHERE nombre_usuario = 'login05'").executeUpdate();
		em.clear();

		String detalle = "El usuario o la contraseña no son correctos. Revísalos y vuelve a intentarlo.";
		comprobarError(entrar("login04", "otra"), 401, "CREDENCIALES_INCORRECTAS")
				.andExpect(jsonPath("$.detail").value(detalle));
		comprobarError(entrar("no-existe", CONTRASENA), 401, "CREDENCIALES_INCORRECTAS")
				.andExpect(jsonPath("$.detail").value(detalle));
		comprobarError(entrar("login05", CONTRASENA), 401, "CREDENCIALES_INCORRECTAS")
				.andExpect(jsonPath("$.detail").value(detalle));
	}

	@Test
	void unaContrasenaDeMasDe72BytesNoEsUnErrorInterno() throws Exception {
		crearUsuario("login06", Rol.COMERCIAL);

		// 72 letras, pero 144 bytes: pasa la validación y supera lo que admite BCrypt.
		comprobarError(entrar("login06", "ñ".repeat(72)), 401, "CREDENCIALES_INCORRECTAS");
	}

	@Test
	void faltanDatos() throws Exception {
		comprobarError(entrar("", ""), 400, "DATOS_NO_VALIDOS")
				.andExpect(jsonPath("$.errores[*].campo", containsInAnyOrder("usuario", "contrasena")));
	}

	// --- Límite de intentos (contrato §4.4) ---

	@Test
	void trasCincoFallosNiLaContrasenaCorrectaEntra() throws Exception {
		crearUsuario("login07", Rol.COMERCIAL);
		for (int i = 0; i < 5; i++) {
			comprobarError(entrar("login07", "otra"), 401, "CREDENCIALES_INCORRECTAS");
		}

		ResultActions respuesta = comprobarError(entrar("login07", CONTRASENA), 429, "DEMASIADAS_PETICIONES")
				.andExpect(header().exists(HttpHeaders.RETRY_AFTER));

		long espera = Long.parseLong(respuesta.andReturn().getResponse().getHeader(HttpHeaders.RETRY_AFTER));
		assertThat(espera).isBetween(14 * 60L, 15 * 60L);
	}

	@Test
	void elLimiteTambienCuentaParaUsuariosQueNoExisten() throws Exception {
		for (int i = 0; i < 5; i++) {
			entrar("inventado", "otra").andExpect(status().isUnauthorized());
		}

		comprobarError(entrar("INVENTADO", "otra"), 429, "DEMASIADAS_PETICIONES");
	}

	@Test
	void unAccesoCorrectoPoneElContadorACero() throws Exception {
		crearUsuario("login08", Rol.COMERCIAL);
		for (int i = 0; i < 4; i++) {
			entrar("login08", "otra");
		}
		entrar("login08", CONTRASENA).andExpect(status().isOk());

		comprobarError(entrar("login08", "otra"), 401, "CREDENCIALES_INCORRECTAS");
		entrar("login08", CONTRASENA).andExpect(status().isOk());
	}

	// --- Logs (R4-06, PC-14) ---

	@Test
	void losLogsNoLlevanContrasenasNiTokensNiNombres(CapturedOutput salida) throws Exception {
		Usuario usuario = crearUsuario("login09", Rol.COMERCIAL);

		entrar("login09", "fallida-secreta");
		String token = JsonPath.read(entrar("login09", CONTRASENA).andReturn().getResponse().getContentAsString(),
				"$.token");

		assertThat(salida).contains("\"evento\":\"LOGIN_FALLIDO\"", "\"usuarioId\":\"" + usuario.getCodigo() + "\"");
		assertThat(salida.getOut().lines().filter(linea -> linea.contains("POST /auth/login -> 200")))
				.singleElement().asString().contains("\"usuarioId\":\"" + usuario.getCodigo() + "\"");
		assertThat(salida).doesNotContain("fallida-secreta", CONTRASENA, token, "login09");
	}

	// --- Ayudas ---

	private Usuario crearUsuario(String nombreUsuario, Rol... roles) {
		Usuario usuario = new Usuario(nombreUsuario, "Nombre de " + nombreUsuario, passwordEncoder.encode(CONTRASENA),
				Set.of(roles));
		em.persist(usuario);
		em.flush();
		return usuario;
	}

	private ResultActions entrar(String usuario, String contrasena) throws Exception {
		return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"usuario\": \"%s\", \"contrasena\": \"%s\"}".formatted(usuario, contrasena)));
	}

	private static ResultActions comprobarError(ResultActions respuesta, int estado, String codigo) throws Exception {
		return respuesta
				.andExpect(status().is(estado))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.codigo").value(codigo))
				.andExpect(jsonPath("$.correlationId").isNotEmpty())
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

}
