package com.softworld.backend.clientes;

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
 * Comprueba contra PostgreSQL real que la migración V2 (clientes) aplica las reglas de ADR-005.
 * Cada test se deshace al terminar ({@code @Transactional}).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MigracionClientesTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void generaElCodigoDelClienteAPartirDelId() {
		Map<String, Object> cliente = insertarCliente("Talleres Ficticios del Norte");

		long id = (Long) cliente.get("id");
		assertThat(cliente.get("codigo")).isEqualTo("CLI-%04d".formatted(id));
	}

	@Test
	void elCodigoNoSeTruncaConMasDeCuatroCifras() {
		String codigo = jdbc.queryForObject("""
				INSERT INTO cliente (id, nombre)
				OVERRIDING SYSTEM VALUE VALUES (12345, 'Cliente Ficticio')
				RETURNING codigo
				""", String.class);

		assertThat(codigo).isEqualTo("CLI-12345");
	}

	@Test
	void unClienteNuevoEstaActivoYPuedeNoTenerContacto() {
		Map<String, Object> cliente = jdbc.queryForMap("""
				SELECT estado, telefono, email FROM cliente WHERE id = ?
				""", insertarCliente("Ferretería Ficticia").get("id"));

		assertThat(cliente.get("estado")).isEqualTo("ACTIVO");
		assertThat(cliente.get("telefono")).isNull();
		assertThat(cliente.get("email")).isNull();
	}

	@Test
	void admiteDosClientesConElMismoNombre() {
		insertarCliente("Suministros Ficticios");
		insertarCliente("Suministros Ficticios");

		Integer total = jdbc.queryForObject("SELECT count(*) FROM cliente WHERE nombre = 'Suministros Ficticios'",
				Integer.class);
		assertThat(total).isEqualTo(2);
	}

	@Test
	void rechazaUnEstadoQueNoEstaEnElContrato() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO cliente (nombre, estado) VALUES ('Cliente Ficticio', 'BLOQUEADO')"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_cliente_estado");
	}

	private Map<String, Object> insertarCliente(String nombre) {
		return jdbc.queryForMap("INSERT INTO cliente (nombre) VALUES (?) RETURNING id, codigo", nombre);
	}

}
