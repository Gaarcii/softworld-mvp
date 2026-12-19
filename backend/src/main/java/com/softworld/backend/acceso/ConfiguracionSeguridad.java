package com.softworld.backend.acceso;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.softworld.backend.compartido.web.ConfiguracionApi;

/**
 * Reglas de acceso a la API (contrato §4, ADR-006): todo exige un token salvo el login y la salud.
 *
 * <p>{@code @EnableMethodSecurity} activa {@code @PreAuthorize}, con el que cada operación declara su rol.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class ConfiguracionSeguridad {

	/**
	 * Los errores que saltan en los filtros ocurren antes del controlador. Se envían a {@code ManejadorErrores} a través
	 * de {@code handlerExceptionResolver} para que salgan con el mismo formato que los demás.
	 */
	@Bean
	SecurityFilterChain reglas(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errores) throws Exception {

		AuthenticationEntryPoint sinAutenticar = (request, response, e) -> {
			// Obligatoria en un 401 (RFC 9110): dice cómo hay que autenticarse.
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
			errores.resolveException(request, response, null, e);
		};
		AccessDeniedHandler sinPermiso = (request, response, e) -> errores.resolveException(request, response, null, e);

		return http
				.authorizeHttpRequests(rutas -> rutas
						.requestMatchers(HttpMethod.POST, ConfiguracionApi.PREFIJO + "/auth/login").permitAll()
						.requestMatchers(HttpMethod.GET, ConfiguracionApi.PREFIJO + "/salud").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(servidor -> servidor
						.jwt(jwt -> jwt.jwtAuthenticationConverter(lectorDeRoles()))
						.authenticationEntryPoint(sinAutenticar)
						.accessDeniedHandler(sinPermiso))
				.exceptionHandling(excepciones -> excepciones
						.authenticationEntryPoint(sinAutenticar)
						.accessDeniedHandler(sinPermiso))
				.sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// CSRF aprovecha que el navegador envía solo las cookies. Aquí el token va en una cabecera que pone la PWA.
				.csrf(csrf -> csrf.disable())
				.build();
	}

	/** Spring lee por defecto el campo {@code scope}. El nuestro es {@code roles}, y {@code hasRole} espera {@code ROLE_}. */
	private static JwtAuthenticationConverter lectorDeRoles() {
		JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
		roles.setAuthoritiesClaimName(EmisorTokens.CAMPO_ROLES);
		roles.setAuthorityPrefix("ROLE_");

		JwtAuthenticationConverter lector = new JwtAuthenticationConverter();
		lector.setJwtGrantedAuthoritiesConverter(roles);
		return lector;
	}

}
