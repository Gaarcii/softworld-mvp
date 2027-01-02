package com.softworld.backend.compartido.registro;

import java.util.Map;

import org.slf4j.MDC;

import com.softworld.backend.compartido.error.CodigoError;

/**
 * Lo que cada módulo sabe de la petición en curso y tiene que salir en su línea de log (contrato §10).
 *
 * <p>Aquí solo se anota, en el MDC. La línea la escribe {@link FiltroRegistro} al terminar, cuando ya se conocen la
 * duración y el resultado: así hay una sola por petición, con todos los campos.
 *
 * <p>Nunca se anotan nombres, contactos, contraseñas, tokens ni textos escritos por la persona usuaria (R4-06).
 */
public final class RegistroPeticion {

	static final String EVENTO = "evento";
	static final String USUARIO_ID = "usuarioId";
	static final String ROL = "rol";
	static final String RESULTADO = "resultado";

	private RegistroPeticion() {
	}

	/**
	 * Qué ha pasado en la petición. Si se anota más de un evento, queda el último.
	 *
	 * @param campos campos del contrato (§10), como {@code pedidoId}
	 */
	public static void anotar(Evento evento, Map<String, ?> campos) {
		MDC.put(EVENTO, evento.name());
		campos.forEach((campo, valor) -> MDC.put(campo, String.valueOf(valor)));
	}

	public static void anotar(Evento evento) {
		anotar(evento, Map.of());
	}

	/** Quién hace la petición, por su código ({@code USR-003}). */
	static void anotarUsuario(String codigo, String rol) {
		MDC.put(USUARIO_ID, codigo);
		MDC.put(ROL, rol);
	}

	/** Con qué error termina. Si no se anota ninguno, el resultado es {@code OK}. */
	public static void anotarError(CodigoError codigo) {
		MDC.put(RESULTADO, codigo.name());
	}

}
