package com.softworld.backend.acceso;

import java.time.Duration;
import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Piezas para emitir y comprobar tokens y para comparar contraseñas (ADR-006). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesJwt.class)
class ConfiguracionJwt {

	/** HS256 exige una clave de al menos 256 bits. */
	private static final int BYTES_MINIMOS = 32;

	@Bean
	JwtEncoder jwtEncoder(PropiedadesJwt propiedades) {
		return NimbusJwtEncoder.withSecretKey(leerClave(propiedades)).algorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	JwtDecoder jwtDecoder(PropiedadesJwt propiedades) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(leerClave(propiedades))
				.macAlgorithm(MacAlgorithm.HS256).build();
		// Sin los 60 segundos de margen que da Spring por defecto: emite y comprueba la misma máquina.
		decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
		return decoder;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** El backend no arranca con una clave que falta, no es Base64 o es corta. El mensaje nunca incluye la clave. */
	private static SecretKey leerClave(PropiedadesJwt propiedades) {
		byte[] clave;
		try {
			clave = Base64.getDecoder().decode(propiedades.clave());
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("JWT_CLAVE no está en Base64. Genera una con: openssl rand -base64 32");
		}
		if (clave.length < BYTES_MINIMOS) {
			throw new IllegalStateException("JWT_CLAVE falta o es corta. Genera una con: openssl rand -base64 32");
		}
		return new SecretKeySpec(clave, "HmacSHA256");
	}

}
