package com.softworld.backend.acceso;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Emite los tokens de acceso (ADR-006). No llevan el nombre: el contenido de un JWT va firmado, pero no cifrado. */
@Component
class EmisorTokens {

	static final String CAMPO_ROLES = "roles";

	private final JwtEncoder jwtEncoder;
	private final PropiedadesJwt propiedades;
	private final Clock reloj;

	EmisorTokens(JwtEncoder jwtEncoder, PropiedadesJwt propiedades, Clock reloj) {
		this.jwtEncoder = jwtEncoder;
		this.propiedades = propiedades;
		this.reloj = reloj;
	}

	Jwt emitir(Usuario usuario) {
		// Un JWT guarda las fechas en segundos. Se recorta aquí para que caducaEn coincida con la del token.
		Instant ahora = reloj.instant().truncatedTo(ChronoUnit.SECONDS);
		List<String> roles = usuario.getRoles().stream().map(Rol::name).toList();

		JwtClaimsSet contenido = JwtClaimsSet.builder()
				.subject(usuario.getCodigo())
				.claim(CAMPO_ROLES, roles)
				.issuedAt(ahora)
				.expiresAt(ahora.plus(propiedades.duracion()))
				.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(contenido));
	}

}
