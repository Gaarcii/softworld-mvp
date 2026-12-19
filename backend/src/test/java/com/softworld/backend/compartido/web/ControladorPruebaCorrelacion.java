package com.softworld.backend.compartido.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador que solo existe en los tests: devuelve lo que hay en el MDC mientras se atiende la petición, para que
 * {@link FiltroCorrelacionTest} pueda comprobar qué ha dejado el filtro.
 */
@RestController
@RequestMapping("/pruebas/correlacion")
class ControladorPruebaCorrelacion {

	@GetMapping
	Map<String, String> mdc() {
		Map<String, String> mdc = new LinkedHashMap<>();
		mdc.put("correlationId", MDC.get("correlationId"));
		mdc.put("versionCliente", MDC.get("versionCliente"));
		mdc.put("intento", MDC.get("intento"));
		return mdc;
	}

}
