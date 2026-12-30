package com.softworld.backend.compartido.error;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.softworld.backend.compartido.registro.Evento;
import com.softworld.backend.compartido.registro.RegistroPeticion;
import com.softworld.backend.compartido.web.FiltroCorrelacion;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Convierte las excepciones de los controladores en respuestas Problem Details, RFC 9457 (D-08, contrato §8).
 *
 * <p>Todas llevan {@code codigo} y {@code correlationId}. Spring elige siempre el método con la excepción más concreta,
 * así que {@link #errorInesperado} solo recibe las que no atiende ningún otro.
 *
 * <p>Los errores que saltan en los filtros de Spring Security ocurren antes del controlador: los envía aquí
 * {@code ConfiguracionSeguridad}, del módulo {@code acceso}.
 */
@RestControllerAdvice
public class ManejadorErrores {

	private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

	/** Coincide con la primera espera de la PWA (contrato §9.3, S-38). */
	private static final String SEGUNDOS_PARA_REINTENTAR = "2";

	/** Errores previstos en el contrato que lanza cualquier módulo. */
	@ExceptionHandler
	ProblemDetail errorDeNegocio(ErrorDeNegocio e, HttpServletRequest request) {
		ProblemDetail problema = crearProblema(e.getCodigo(), e.getMessage(), request);

		for (Map.Entry<String, Object> dato : e.getDatosExtra().entrySet()) {
			problema.setProperty(dato.getKey(), dato.getValue());
		}
		return problema;
	}

	/** Como cualquier error de negocio, pero con la cabecera que dice cuánto hay que esperar. */
	@ExceptionHandler
	ProblemDetail demasiadasPeticiones(DemasiadasPeticiones e, HttpServletRequest request,
			HttpServletResponse response) {
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(e.getSegundosDeEspera()));
		return errorDeNegocio(e, request);
	}

	/** Sin token, o con uno falso o caducado. El motivo concreto no se cuenta. */
	@ExceptionHandler(AuthenticationException.class)
	ProblemDetail noAutenticado(HttpServletRequest request) {
		return crearProblema(CodigoError.NO_AUTENTICADO, "Tu sesión no es válida o ha caducado. Vuelve a entrar.",
				request);
	}

	/** El token es válido, pero su rol no permite la operación. Sin este método, sería un error inesperado (500). */
	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail accesoDenegado(HttpServletRequest request) {
		RegistroPeticion.anotar(Evento.ACCESO_DENEGADO);
		return crearProblema(CodigoError.ACCESO_DENEGADO,
				"Tu usuario no tiene permiso para esta operación. Si crees que es un error, contacta con administración.",
				request);
	}

	/** El cuerpo se ha leído bien, pero algún campo no cumple las validaciones. */
	@ExceptionHandler
	ProblemDetail datosNoValidos(MethodArgumentNotValidException e, HttpServletRequest request) {
		List<CampoNoValido> errores = new ArrayList<>();
		for (FieldError error : e.getFieldErrors()) {
			errores.add(new CampoNoValido(error.getField(), error.getDefaultMessage()));
		}

		ProblemDetail problema = crearProblema(CodigoError.DATOS_NO_VALIDOS,
				"Revisa los campos marcados y vuelve a intentarlo.", request);
		problema.setProperty("errores", errores);
		return problema;
	}

	/** El cuerpo no se puede leer, por ejemplo un JSON mal escrito: no se sabe qué campo falla. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail cuerpoIlegible(HttpServletRequest request) {
		return crearProblema(CodigoError.DATOS_NO_VALIDOS,
				"No hemos podido leer los datos enviados. Revísalos y vuelve a intentarlo.", request);
	}

	/** Un parámetro de la URL es de otro tipo, está fuera de rango o falta. */
	@ExceptionHandler({ MethodArgumentTypeMismatchException.class, HandlerMethodValidationException.class,
			MissingServletRequestParameterException.class })
	ProblemDetail parametroNoValido(HttpServletRequest request) {
		return crearProblema(CodigoError.PARAMETRO_NO_VALIDO,
				"Revisa los datos de la búsqueda y vuelve a intentarlo.", request);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ProblemDetail rutaNoEncontrada(HttpServletRequest request) {
		return crearProblema(CodigoError.RECURSO_NO_ENCONTRADO, "La dirección solicitada no existe.", request);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	ProblemDetail metodoNoPermitido(HttpServletRequest request) {
		return crearProblema(CodigoError.METODO_NO_PERMITIDO,
				"Esta operación no está disponible en esta dirección.", request);
	}

	/**
	 * La base de datos no responde, o una fila sigue bloqueada pasado el tiempo máximo. Es un fallo pasajero: la PWA
	 * reintenta con el mismo {@code idOrigen}.
	 */
	@ExceptionHandler({ CannotCreateTransactionException.class, DataAccessResourceFailureException.class,
			PessimisticLockingFailureException.class, QueryTimeoutException.class })
	ProblemDetail servicioNoDisponible(Exception e, HttpServletRequest request, HttpServletResponse response) {
		log.error("La base de datos no responde", e);
		RegistroPeticion.anotar(Evento.SERVICIO_NO_DISPONIBLE);
		response.setHeader(HttpHeaders.RETRY_AFTER, SEGUNDOS_PARA_REINTENTAR);
		return crearProblema(CodigoError.SERVICIO_NO_DISPONIBLE,
				"El servicio no responde en este momento. Espera unos segundos y vuelve a intentarlo.", request);
	}

	/** Fallos no previstos: el detalle queda en el log y nunca sale en la respuesta. */
	@ExceptionHandler
	ProblemDetail errorInesperado(Exception e, HttpServletRequest request) {
		log.error("Error no previsto", e);
		RegistroPeticion.anotar(Evento.ERROR_INTERNO);
		return crearProblema(CodigoError.ERROR_INTERNO, "Ha ocurrido un error. Inténtalo de nuevo en unos minutos.",
				request);
	}

	private ProblemDetail crearProblema(CodigoError codigo, String mensaje, HttpServletRequest request) {
		RegistroPeticion.anotarError(codigo);

		ProblemDetail problema = ProblemDetail.forStatusAndDetail(codigo.getEstado(), mensaje);
		problema.setTitle(codigo.getTitulo());
		problema.setType(codigo.getTipo());
		problema.setInstance(URI.create(request.getRequestURI()));
		problema.setProperty("codigo", codigo.name());
		problema.setProperty("correlationId", MDC.get(FiltroCorrelacion.MDC_CORRELATION_ID));
		return problema;
	}

}
