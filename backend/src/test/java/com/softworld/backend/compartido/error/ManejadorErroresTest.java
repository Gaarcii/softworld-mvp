package com.softworld.backend.compartido.error;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.softworld.backend.TestcontainersConfiguration;

/** Especificación del manejador de errores (SETUP-05, problema 2). Contrato §8, D-08 y PC-13. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class ManejadorErroresTest {

	private static final String RUTA = "/api/v1/pruebas/errores";

	@Autowired
	MockMvc mvc;

	// --- Errores de negocio ---

	@Test
	void paso1_unErrorDeNegocioDevuelveEstadoTituloYDetalle() throws Exception {
		mvc.perform(get(RUTA + "/pedido"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.title").value("No se encuentra el pedido"))
				.andExpect(jsonPath("$.detail").value("No encontramos ese pedido. Revisa el código."));
	}

	@Test
	void paso2_llevaCodigoTipoRutaYCorrelationId() throws Exception {
		String correlationId = UUID.randomUUID().toString();

		mvc.perform(get(RUTA + "/pedido").header("X-Correlation-Id", correlationId))
				.andExpect(header().string("X-Correlation-Id", correlationId))
				.andExpect(jsonPath("$.correlationId").value(correlationId))
				.andExpect(jsonPath("$.codigo").value("PEDIDO_NO_ENCONTRADO"))
				.andExpect(jsonPath("$.type").value("https://softworld.example/errores/pedido-no-encontrado"))
				.andExpect(jsonPath("$.instance").value(RUTA + "/pedido"));
	}

	@Test
	void paso3_llevaLosDatosExtraDelError() throws Exception {
		mvc.perform(get(RUTA + "/stock"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"))
				.andExpect(jsonPath("$.lineas[0].productoId").value("PRD-0051"))
				.andExpect(jsonPath("$.lineas[0].disponible").value(0));
	}

	// --- Errores no previstos ---

	@Test
	void paso4_unErrorInesperadoNoCuentaNadaInterno() throws Exception {
		comprobarError(mvc.perform(get(RUTA + "/inesperado")), 500, "ERROR_INTERNO")
				.andExpect(jsonPath("$.detail").value("Ha ocurrido un error. Inténtalo de nuevo en unos minutos."))
				.andExpect(content().string(not(containsString("SELECT"))))
				.andExpect(content().string(not(containsString("Exception"))));
	}

	@Test
	void sinBaseDeDatosPideReintentarSinContarNadaInterno() throws Exception {
		comprobarError(mvc.perform(get(RUTA + "/sin-base-de-datos")), 503, "SERVICIO_NO_DISPONIBLE")
				.andExpect(header().string("Retry-After", "2"))
				.andExpect(content().string(not(containsString("localhost:5433"))));
	}

	// --- Datos del cuerpo ---

	@Test
	void paso5_indicaCadaCampoQueEstaMal() throws Exception {
		comprobarError(enviarDatos("{ \"nombre\": \"\", \"cantidad\": 0 }"), 400, "DATOS_NO_VALIDOS")
				.andExpect(jsonPath("$.errores[*].campo", containsInAnyOrder("nombre", "cantidad")))
				.andExpect(jsonPath("$.errores[*].mensaje",
						containsInAnyOrder("Escribe un nombre", "La cantidad mínima es 1")));
	}

	@Test
	void paso5_unJsonMalEscritoTambienSonDatosNoValidos() throws Exception {
		comprobarError(enviarDatos("{ esto no es json"), 400, "DATOS_NO_VALIDOS")
				.andExpect(jsonPath("$.detail")
						.value("No hemos podido leer los datos enviados. Revísalos y vuelve a intentarlo."))
				.andExpect(jsonPath("$.errores").doesNotExist());
	}

	// --- Parámetros y rutas ---

	@Test
	void paso6_unParametroConLetrasNoEsValido() throws Exception {
		comprobarError(mvc.perform(get(RUTA + "/parametro?pagina=abc")), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso6_unParametroFueraDeRangoNoEsValido() throws Exception {
		comprobarError(mvc.perform(get(RUTA + "/parametro?pagina=-1")), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso6_unParametroQueFaltaNoEsValido() throws Exception {
		comprobarError(mvc.perform(get(RUTA + "/parametro")), 400, "PARAMETRO_NO_VALIDO");
	}

	@Test
	void paso6_unaRutaQueNoExiste() throws Exception {
		comprobarError(mvc.perform(get("/api/v1/no-existe")), 404, "RECURSO_NO_ENCONTRADO");
	}

	@Test
	void paso6_unMetodoQueLaRutaNoAdmite() throws Exception {
		comprobarError(mvc.perform(post(RUTA + "/pedido").with(csrf())), 405, "METODO_NO_PERMITIDO");
	}

	// --- Ayudas ---

	private ResultActions enviarDatos(String json) throws Exception {
		return mvc.perform(post(RUTA + "/datos").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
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
