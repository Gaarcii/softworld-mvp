package com.softworld.backend.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.softworld.backend.TestcontainersConfiguration;

/**
 * Comprueba contra PostgreSQL real que la migración V1 (usuarios y roles) aplica las reglas de ADR-005.
 * Cada test se deshace al terminar ({@code @Transactional}).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MigracionAccesoTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void generaElCodigoDelUsuarioAPartirDelId() {
		Map<String, Object> usuario = insertarUsuario("comercial03");

		long id = (Long) usuario.get("id");
		assertThat(usuario.get("codigo")).isEqualTo("USR-%03d".formatted(id));
	}

	@Test
	void elCodigoNoSeTruncaConMasDeTresCifras() {
		String codigo = jdbc.queryForObject("""
				INSERT INTO usuario (id, nombre_usuario, nombre, contrasena_hash)
				OVERRIDING SYSTEM VALUE VALUES (12345, 'almacen99', 'Almacén 99', 'hash')
				RETURNING codigo
				""", String.class);

		assertThat(codigo).isEqualTo("USR-12345");
	}

	@Test
	void unUsuarioNuevoEstaActivo() {
		Map<String, Object> usuario = insertarUsuario("soporte01");

		Boolean activo = jdbc.queryForObject("SELECT activo FROM usuario WHERE id = ?", Boolean.class, usuario.get("id"));
		assertThat(activo).isTrue();
	}

	@Test
	void rechazaUnNombreDeUsuarioRepetido() {
		insertarUsuario("comercial03");

		assertThatThrownBy(() -> insertarUsuario("comercial03"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uq_usuario_nombre_usuario");
	}

	@Test
	void rechazaUnNombreDeUsuarioConMayusculas() {
		assertThatThrownBy(() -> insertarUsuario("Comercial03"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_usuario_nombre_usuario_minusculas");
	}

	@Test
	void unUsuarioPuedeTenerVariosRoles() {
		Object id = insertarUsuario("operacion01").get("id");

		jdbc.update("INSERT INTO usuario_rol (usuario_id, rol) VALUES (?, 'OPERACION'), (?, 'SOPORTE')", id, id);

		Integer roles = jdbc.queryForObject("SELECT count(*) FROM usuario_rol WHERE usuario_id = ?", Integer.class, id);
		assertThat(roles).isEqualTo(2);
	}

	@Test
	void rechazaUnRolQueNoEstaEnElContrato() {
		Object id = insertarUsuario("comercial04").get("id");

		assertThatThrownBy(() -> jdbc.update("INSERT INTO usuario_rol (usuario_id, rol) VALUES (?, 'DIRECCION')", id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_usuario_rol_rol");
	}

	@Test
	void rechazaUnRolDeUnUsuarioQueNoExiste() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO usuario_rol (usuario_id, rol) VALUES (-1, 'COMERCIAL')"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("fk_usuario_rol_usuario");
	}

	private Map<String, Object> insertarUsuario(String nombreUsuario) {
		return jdbc.queryForMap("""
				INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash)
				VALUES (?, 'Usuario de prueba', 'hash')
				RETURNING id, codigo
				""", nombreUsuario);
	}

}
