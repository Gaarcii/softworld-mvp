package com.softworld.backend.compartido.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación del filtro de correlación (SETUP-05, problema 1). Contrato §3 (cabeceras), §10 (campos de log),
 * D-09 y R4-02.
 *
 * <p>El filtro deja en el MDC tres claves, con los nombres de los campos de log del contrato (§10):
 * {@code correlationId}, {@code versionCliente} e {@code intento}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FiltroCorrelacionTest {

	private static final String RUTA = "/api/v1/pruebas/correlacion";
	private static final String CORRELATION_ID = "X-Correlation-Id";

	@Autowired
	MockMvc mvc;

	// --- X-Correlation-Id ---

	@Test
	@WithMockUser
	void generaUnCorrelationIdSiLaPeticionNoLoTrae() throws Exception {
		MvcResult resultado = mvc.perform(get(RUTA)).andExpect(status().isOk()).andReturn();

		String devuelto = resultado.getResponse().getHeader(CORRELATION_ID);
		assertThat(devuelto).isNotBlank();
		assertThatNoException().isThrownBy(() -> UUID.fromString(devuelto));
	}

	@Test
	@WithMockUser
	void devuelveElMismoCorrelationIdSiEsUnUuidValido() throws Exception {
		String enviado = UUID.randomUUID().toString();

		MvcResult resultado = mvc.perform(get(RUTA).header(CORRELATION_ID, enviado)).andReturn();

		assertThat(resultado.getResponse().getHeader(CORRELATION_ID)).isEqualTo(enviado);
	}

	@Test
	@WithMockUser
	void generaUnoNuevoSiElRecibidoNoEsUnUuidValido() throws Exception {
		// Un intento de inyectar una línea falsa en el log (R4-06).
		String enviado = "hola\r\nERROR PEDIDO_BORRADO";

		MvcResult resultado = mvc.perform(get(RUTA).header(CORRELATION_ID, enviado)).andReturn();

		String devuelto = resultado.getResponse().getHeader(CORRELATION_ID);
		assertThat(devuelto).isNotEqualTo(enviado);
		assertThatNoException().isThrownBy(() -> UUID.fromString(devuelto));
	}

	@Test
	@WithMockUser
	void dejaElCorrelationIdEnElMdcMientrasSeAtiendeLaPeticion() throws Exception {
		String enviado = UUID.randomUUID().toString();

		mvc.perform(get(RUTA).header(CORRELATION_ID, enviado))
				.andExpect(jsonPath("$.correlationId").value(enviado));
	}

	@Test
	@WithMockUser
	void limpiaElMdcAlTerminarLaPeticion() throws Exception {
		mvc.perform(get(RUTA).header(CORRELATION_ID, UUID.randomUUID().toString())
				.header("X-Version-Cliente", "1.0.0")
				.header("X-Intento", "2"));

		// MockMvc atiende la petición en este mismo hilo: si el filtro no limpia, los valores se quedarían aquí
		// y se colarían en los logs de la siguiente petición que atendiera el hilo.
		assertThat(MDC.get("correlationId")).isNull();
		assertThat(MDC.get("versionCliente")).isNull();
		assertThat(MDC.get("intento")).isNull();
	}

	@Test
	void devuelveElCorrelationIdAunqueLaPeticionNoEsteAutenticada() throws Exception {
		// Sin @WithMockUser: Spring Security corta la petición con 401 antes de llegar al controlador.
		// El correlationId tiene que ir también en estas respuestas (contrato §3: «se devuelve siempre»).
		MvcResult resultado = mvc.perform(get(RUTA)).andExpect(status().isUnauthorized()).andReturn();

		assertThat(resultado.getResponse().getHeader(CORRELATION_ID)).isNotBlank();
	}

	// --- X-Version-Cliente ---

	@Test
	@WithMockUser
	void dejaLaVersionDelClienteEnElMdc() throws Exception {
		mvc.perform(get(RUTA).header("X-Version-Cliente", "1.0.0"))
				.andExpect(jsonPath("$.versionCliente").value("1.0.0"));
	}

	@Test
	@WithMockUser
	void usaDesconocidaSiNoLlegaLaVersionDelCliente() throws Exception {
		mvc.perform(get(RUTA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.versionCliente").value("desconocida"));
	}

	@Test
	@WithMockUser
	void usaDesconocidaSiLaVersionDelClienteNoTieneElFormatoXYZ() throws Exception {
		mvc.perform(get(RUTA).header("X-Version-Cliente", "1.0.0\r\nERROR falso"))
				.andExpect(jsonPath("$.versionCliente").value("desconocida"));
	}

	// --- X-Intento ---

	@Test
	@WithMockUser
	void dejaElIntentoEnElMdc() throws Exception {
		mvc.perform(get(RUTA).header("X-Intento", "2"))
				.andExpect(jsonPath("$.intento").value("2"));
	}

	@Test
	@WithMockUser
	void noRegistraElIntentoSiNoEsUnNumero() throws Exception {
		mvc.perform(get(RUTA).header("X-Intento", "abc"))
				.andExpect(jsonPath("$.intento").doesNotExist());
	}

}
