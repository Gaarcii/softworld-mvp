package com.softworld.backend;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL real para los tests de integración (ADR-004).
 *
 * <p>{@code @ServiceConnection} hace que Spring Boot arranque el contenedor y use su URL, usuario y
 * contraseña en lugar de {@code spring.datasource.*}: los tests no necesitan el {@code .env} ni la
 * base de datos de Docker Compose. Al ser un bean, el contenedor se comparte entre todas las clases
 * de test que importen esta configuración y reutilicen el mismo contexto.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	/** La misma imagen que {@code docker-compose.yml}. Si cambias una, cambia la otra. */
	static final String IMAGEN_POSTGRES = "postgres:17-alpine";

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgres() {
		return new PostgreSQLContainer(IMAGEN_POSTGRES);
	}

}
