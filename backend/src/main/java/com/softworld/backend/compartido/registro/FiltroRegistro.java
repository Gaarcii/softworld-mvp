package com.softworld.backend.compartido.registro;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.softworld.backend.compartido.web.ConfiguracionApi;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Mide cada petición a la API, avisa con {@link PeticionAtendida} y escribe su línea de log (contrato §10, R4-06).
 *
 * <p>Va justo después de {@code FiltroCorrelacion}, que limpia el MDC al final, y antes que Spring Security, para contar
 * también las peticiones que esta rechaza.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class FiltroRegistro extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(FiltroRegistro.class);

	private static final Set<String> SOLO_LEEN = Set.of("GET", "HEAD", "OPTIONS");

	private final ApplicationEventPublisher avisos;

	FiltroRegistro(ApplicationEventPublisher avisos) {
		this.avisos = avisos;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith(ConfiguracionApi.PREFIJO + "/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {

		long inicio = System.nanoTime();
		// Guarda la respuesta para saber cuánto ocupa (K1). Son JSON pequeños: la lista más larga tiene 100 elementos.
		ContentCachingResponseWrapper respuesta = new ContentCachingResponseWrapper(response);
		// Si la cadena falla sin responder, el servidor de aplicaciones responde 500.
		int estadoHttp = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
		int bytes = 0;

		try {
			chain.doFilter(request, respuesta);
			estadoHttp = respuesta.getStatus();
			bytes = respuesta.getContentSize();
			respuesta.copyBodyToResponse();
		} finally {
			long duracionMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio);
			String operacion = request.getMethod() + " " + rutaSinCodigos(request);

			avisos.publishEvent(new PeticionAtendida(operacion, estadoHttp, duracionMs));
			if (MDC.get(RegistroPeticion.EVENTO) != null || !SOLO_LEEN.contains(request.getMethod())) {
				escribirLinea(operacion, estadoHttp, bytes, duracionMs);
			}
		}
	}

	private static void escribirLinea(String operacion, int estadoHttp, int bytes, long duracionMs) {
		if (MDC.get(RegistroPeticion.EVENTO) == null) {
			RegistroPeticion.anotar(Evento.PETICION);
		}
		if (MDC.get(RegistroPeticion.RESULTADO) == null) {
			MDC.put(RegistroPeticion.RESULTADO, estadoHttp < 400 ? "OK" : "HTTP_" + estadoHttp);
		}

		Evento evento = Evento.valueOf(MDC.get(RegistroPeticion.EVENTO));
		log.atLevel(evento.getNivel())
				.addKeyValue("duracionMs", duracionMs)
				.addKeyValue("bytesRespuesta", bytes)
				.log("{} -> {}", operacion, estadoHttp);
	}

	/** La ruta declarada en el controlador, no la recibida: así no entra en el log texto escrito por quien llama. */
	private static String rutaSinCodigos(HttpServletRequest request) {
		Object ruta = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		return ruta == null ? "(sin ruta)" : ruta.toString().replaceFirst("^" + ConfiguracionApi.PREFIJO, "");
	}

}
