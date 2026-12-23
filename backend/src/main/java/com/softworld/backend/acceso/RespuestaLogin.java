package com.softworld.backend.acceso;

import java.time.Instant;

/** Respuesta de {@code POST /auth/login} (contrato §7.2). */
record RespuestaLogin(String token, Instant caducaEn, UsuarioAutenticado usuario) {

	/** Sin esto, escribir la respuesta en un log dejaría el token a la vista (R4-06). */
	@Override
	public String toString() {
		return "RespuestaLogin[caducaEn=" + caducaEn + ", token oculto]";
	}

}
