package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación de las reglas de seguridad (REQ-06). Contrato §4 y §8, ADR-006, PC-10, PC-12 y PC-13.
 *
 * <p>Usa tokens firmados de verdad en lugar de {@code @WithMockUser}, para probar también la firma, la caducidad y la
 * lectura de los roles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SeguridadTest {

	private static final String RUTA_YO = "/api/v1/pruebas/seguridad/yo";
	private static final String RUTA_ALMACEN = "/api/v1/pruebas/seguridad/almacen";

	@Autowired
	MockMvc mvc;

	@Autowired
	JwtEncoder jwtEncoder;

	// --- Paso 1: qué es público y qué no ---

	@Test
	void paso1_elLoginNoPideToken() throws Exception {
		int estado = mvc.perform(post("/api/v1/auth/login")).andReturn().getResponse().getStatus();

		// Sin cuerpo responde 400. Lo importante es que no lo corte la seguridad.
		assertThat(estado).isNotIn(401, 403);
	}

	@Test
	void paso1_laSaludNoPideToken() throws Exception {
		int estado = mvc.perform(get("/api/v1/salud")).andReturn().getResponse().getStatus();

		assertThat(estado).isNotIn(401, 403);
	}

	@Test
	void paso1_conUnTokenValidoSeReconoceAlUsuario() throws Exception {
		mvc.perform(get(RUTA_YO).header(HttpHeaders.AUTHORIZATION, bearer(tokenCon("COMERCIAL"))))
				.andExpect(status().isOk())
				.andExpect(content().string("USR-003"));
	}

	@Test
	void paso1_noSeCreaSesionEnElServidor() throws Exception {
		MvcResult resultado = mvc.perform(get(RUTA_YO).header(HttpHeaders.AUTHORIZATION, bearer(tokenCon("COMERCIAL"))))
				.andExpect(status().isOk()).andReturn();

		assertThat(resultado.getRequest().getSession(false)).isNull();
	}

	// --- Paso 2: 401 con el formato común ---

	@Test
	void paso2_sinTokenRespondeNoAutenticado() throws Exception {
		String correlationId = UUID.randomUUID().toString();

		comprobarError(mvc.perform(get(RUTA_YO).header("X-Correlation-Id", correlationId)), 401, "NO_AUTENTICADO")
				.andExpect(header().string("X-Correlation-Id", correlationId))
				.andExpect(jsonPath("$.correlationId").value(correlationId))
				.andExpect(jsonPath("$.instance").value(RUTA_YO));
	}

	@Test
	void paso2_unTokenInventadoRespondeNoAutenticado() throws Exception {
		comprobarError(mvc.perform(get(RUTA_YO).header(HttpHeaders.AUTHORIZATION, bearer("no.es.un-token"))), 401,
				"NO_AUTENTICADO");
	}

	@Test
	void paso2_unTokenFirmadoConOtraClaveRespondeNoAutenticado() throws Exception {
		JwtEncoder otroEmisor = NimbusJwtEncoder
				.withSecretKey(new SecretKeySpec("una-clave-que-no-es-la-del-backend".getBytes(), "HmacSHA256"))
				.algorithm(MacAlgorithm.HS256).build();
		String token = emitir(otroEmisor, Instant.now(), List.of("ALMACEN"));

		comprobarError(mvc.perform(get(RUTA_YO).header(HttpHeaders.AUTHORIZATION, bearer(token))), 401,
				"NO_AUTENTICADO");
	}

	@Test
	void paso2_unTokenCaducadoRespondeNoAutenticado() throws Exception {
		// Emitido hace 30 minutos y 5 segundos: caducó hace 5 segundos (S-34, sin margen).
		String token = emitir(jwtEncoder, Instant.now().minusSeconds(30 * 60 + 5), List.of("COMERCIAL"));

		comprobarError(mvc.perform(get(RUTA_YO).header(HttpHeaders.AUTHORIZATION, bearer(token))), 401,
				"NO_AUTENTICADO");
	}

	// --- Paso 3: roles y 403 ---

	@Test
	void paso3_elRolCorrectoPuedeHacerLaOperacion() throws Exception {
		mvc.perform(post(RUTA_ALMACEN).header(HttpHeaders.AUTHORIZATION, bearer(tokenCon("ALMACEN"))))
				.andExpect(status().isOk());
	}

	@Test
	void paso3_bastaConQueUnoDeLosRolesSeaElCorrecto() throws Exception {
		mvc.perform(post(RUTA_ALMACEN).header(HttpHeaders.AUTHORIZATION, bearer(tokenCon("SOPORTE", "ALMACEN"))))
				.andExpect(status().isOk());
	}

	@Test
	void paso3_otroRolRespondeAccesoDenegado() throws Exception {
		comprobarError(mvc.perform(post(RUTA_ALMACEN).header(HttpHeaders.AUTHORIZATION, bearer(tokenCon("COMERCIAL")))),
				403, "ACCESO_DENEGADO");
	}

	@Test
	void paso3_sinTokenUnaOperacionConRolRespondeNoAutenticado() throws Exception {
		comprobarError(mvc.perform(post(RUTA_ALMACEN)), 401, "NO_AUTENTICADO");
	}

	// --- Ayudas ---

	private String tokenCon(String... roles) {
		return emitir(jwtEncoder, Instant.now(), List.of(roles));
	}

	/** Token con el contenido de ADR-006: {@code sub}, {@code roles}, {@code iat} y {@code exp} a los 30 minutos. */
	private static String emitir(JwtEncoder emisor, Instant emitido, List<String> roles) {
		JwtClaimsSet contenido = JwtClaimsSet.builder()
				.subject("USR-003")
				.claim("roles", roles)
				.issuedAt(emitido)
				.expiresAt(emitido.plusSeconds(30 * 60))
				.build();
		return emisor.encode(JwtEncoderParameters.from(contenido)).getTokenValue();
	}

	private static String bearer(String token) {
		return "Bearer " + token;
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
