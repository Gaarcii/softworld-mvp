package com.softworld.backend.compartido.web;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Identifica cada petición con un {@code correlationId} para poder seguirla en los logs (D-09, R4-02, contrato §3).
 *
 * <p>Lo devuelve siempre en la respuesta y, mientras se atiende la petición, deja en el MDC los campos de log
 * {@code correlationId}, {@code versionCliente} e {@code intento} (contrato §10).
 *
 * <p>Es el primer filtro en ejecutarse, por delante de Spring Security, para que las respuestas 401 y 403 también
 * lleven el identificador.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroCorrelacion extends OncePerRequestFilter {

	public static final String CABECERA_CORRELATION_ID = "X-Correlation-Id";
	public static final String CABECERA_VERSION_CLIENTE = "X-Version-Cliente";
	public static final String CABECERA_INTENTO = "X-Intento";

	public static final String MDC_CORRELATION_ID = "correlationId";
	public static final String MDC_VERSION_CLIENTE = "versionCliente";
	public static final String MDC_INTENTO = "intento";

	private static final String VERSION_DESCONOCIDA = "desconocida";

	/** Versión con formato X.Y.Z, por ejemplo {@code 1.0.0}. */
	private static final String FORMATO_VERSION = "\\d+\\.\\d+\\.\\d+";

	/** Número de 1 a 3 cifras. */
	private static final String FORMATO_INTENTO = "\\d{1,3}";

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {

		String correlationId = request.getHeader(CABECERA_CORRELATION_ID);
		String versionCliente = request.getHeader(CABECERA_VERSION_CLIENTE);
		String intento = request.getHeader(CABECERA_INTENTO);

		// Los valores que no tienen el formato esperado se descartan: así no entra texto arbitrario en los logs (R4-06).
		if (correlationId == null || !esUuid(correlationId)) {
			correlationId = UUID.randomUUID().toString();
		}
		if (versionCliente == null || !versionCliente.matches(FORMATO_VERSION)) {
			versionCliente = VERSION_DESCONOCIDA;
		}

		// Antes de seguir la cadena: cuando la respuesta empieza a enviarse ya no admite cabeceras nuevas.
		response.setHeader(CABECERA_CORRELATION_ID, correlationId);

		MDC.put(MDC_CORRELATION_ID, correlationId);
		MDC.put(MDC_VERSION_CLIENTE, versionCliente);
		if (intento != null && intento.matches(FORMATO_INTENTO)) {
			MDC.put(MDC_INTENTO, intento);
		}

		try {
			chain.doFilter(request, response);
		} finally {
			// El hilo se reutiliza: sin esto, la siguiente petición heredaría estos datos en sus logs.
			MDC.remove(MDC_CORRELATION_ID);
			MDC.remove(MDC_VERSION_CLIENTE);
			MDC.remove(MDC_INTENTO);
		}
	}

	private boolean esUuid(String texto) {
		try {
			UUID.fromString(texto);
			return true;
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

}
