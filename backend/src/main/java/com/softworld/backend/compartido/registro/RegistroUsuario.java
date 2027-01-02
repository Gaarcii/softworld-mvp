package com.softworld.backend.compartido.registro;

import java.util.stream.Collectors;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Anota quién hace la petición antes de atenderla, para que salga también en los errores. No puede hacerlo
 * {@link FiltroRegistro}, porque se ejecuta antes de que Spring Security lea el token.
 */
@Configuration(proxyBeanMethods = false)
class RegistroUsuario implements WebMvcConfigurer, HandlerInterceptor {

	@Override
	public void addInterceptors(InterceptorRegistry registro) {
		registro.addInterceptor(this);
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (request.getUserPrincipal() instanceof Authentication usuario) {
			// Todos los permisos del token son roles (ADR-006).
			String roles = usuario.getAuthorities().stream()
					.map(permiso -> String.valueOf(permiso.getAuthority()))
					.filter(permiso -> permiso.startsWith("ROLE_"))
					.map(permiso -> permiso.substring("ROLE_".length()))
					.sorted()
					.collect(Collectors.joining(","));
			RegistroPeticion.anotarUsuario(usuario.getName(), roles);
		}
		return true;
	}

}
