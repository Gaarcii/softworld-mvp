package com.softworld.backend.compartido.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Convenciones comunes de la API (contrato §3).
 *
 * <p>Todos los controladores REST del proyecto cuelgan de {@code /api/v1} (D-01): cada controlador declara solo su
 * recurso ({@code /pedidos}, {@code /clientes}...). Actuator y el resto de endpoints de Spring no llevan el prefijo.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionApi implements WebMvcConfigurer {

	public static final String PREFIJO = "/api/v1";

	@Override
	public void configurePathMatch(PathMatchConfigurer configurer) {
		configurer.addPathPrefix(PREFIJO, HandlerTypePredicate.forBasePackage("com.softworld.backend")
				.and(HandlerTypePredicate.forAnnotation(RestController.class)));
	}

}
