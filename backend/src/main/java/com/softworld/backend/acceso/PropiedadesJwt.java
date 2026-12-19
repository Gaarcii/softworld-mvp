package com.softworld.backend.acceso;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración de los tokens ({@code softworld.jwt.*}, ADR-006).
 *
 * @param clave clave de firma en Base64, de 32 bytes como mínimo
 * @param duracion tiempo que vale un token desde que se emite (S-34)
 */
@ConfigurationProperties("softworld.jwt")
record PropiedadesJwt(String clave, Duration duracion) {

	@Override
	public String toString() {
		return "PropiedadesJwt[duracion=" + duracion + ", clave oculta]";
	}

}
