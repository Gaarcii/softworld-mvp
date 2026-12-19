package com.softworld.backend.catalogo;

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
 * Comprueba contra PostgreSQL real que la migración V3 (productos y stock) aplica las reglas de ADR-005.
 * Son pruebas secuenciales: la retención simultánea y el cuadre del retenido con las reservas se prueban en HU-01 y HU-02.
 * Cada test se deshace al terminar ({@code @Transactional}).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MigracionCatalogoTest {

	/** La retención de ADR-005: solo se aplica si hay disponible suficiente, en una única sentencia. */
	private static final String RETENER = """
			UPDATE producto SET stock_retenido = stock_retenido + ?
			WHERE id = ? AND stock_fisico - stock_retenido >= ?
			""";

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void generaElCodigoDelProductoAPartirDelId() {
		Map<String, Object> producto = insertarProducto(35);

		long id = (Long) producto.get("id");
		assertThat(producto.get("codigo")).isEqualTo("PRD-%04d".formatted(id));
	}

	@Test
	void elCodigoNoSeTruncaConMasDeCuatroCifras() {
		String codigo = jdbc.queryForObject("""
				INSERT INTO producto (id, descripcion, unidad, stock_fisico)
				OVERRIDING SYSTEM VALUE VALUES (12345, 'Tornillo M6', 'caja', 10)
				RETURNING codigo
				""", String.class);

		assertThat(codigo).isEqualTo("PRD-12345");
	}

	@Test
	void unProductoNuevoEstaActivoYSinStockRetenido() {
		Map<String, Object> producto = jdbc.queryForMap("SELECT estado, stock_retenido FROM producto WHERE id = ?",
				insertarProducto(35).get("id"));

		assertThat(producto.get("estado")).isEqualTo("ACTIVO");
		assertThat(producto.get("stock_retenido")).isEqualTo(0);
	}

	@Test
	void retieneCuandoHayDisponibleSuficiente() {
		Object id = insertarProducto(35).get("id");

		int filas = jdbc.update(RETENER, 10, id, 10);

		assertThat(filas).isEqualTo(1);
		assertThat(disponible(id)).isEqualTo(25);
	}

	@Test
	void noRetieneNadaSiNoHayDisponibleSuficiente() {
		Object id = insertarProducto(35).get("id");
		jdbc.update(RETENER, 30, id, 30);

		int filas = jdbc.update(RETENER, 10, id, 10);

		assertThat(filas).isZero();
		assertThat(disponible(id)).isEqualTo(5);
	}

	@Test
	void rechazaRetenerMasDeLoQueHayAunqueNoSeCompruebeElDisponible() {
		Object id = insertarProducto(35).get("id");

		assertThatThrownBy(() -> jdbc.update("UPDATE producto SET stock_retenido = 36 WHERE id = ?", id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_producto_stock_retenido_maximo");
	}

	@Test
	void rechazaBajarElStockFisicoPorDebajoDeLoRetenido() {
		Object id = insertarProducto(35).get("id");
		jdbc.update(RETENER, 20, id, 20);

		assertThatThrownBy(() -> jdbc.update("UPDATE producto SET stock_fisico = 10 WHERE id = ?", id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_producto_stock_retenido_maximo");
	}

	@Test
	void rechazaUnStockFisicoNegativo() {
		assertThatThrownBy(() -> insertarProducto(-1))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_producto_stock_fisico_no_negativo");
	}

	@Test
	void rechazaUnStockRetenidoNegativo() {
		Object id = insertarProducto(35).get("id");

		assertThatThrownBy(() -> jdbc.update("UPDATE producto SET stock_retenido = -1 WHERE id = ?", id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_producto_stock_retenido_no_negativo");
	}

	@Test
	void exigeIndicarElStockFisico() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO producto (descripcion, unidad) VALUES ('Tornillo M6', 'caja')"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("stock_fisico");
	}

	@Test
	void rechazaUnEstadoQueNoEstaEnElContrato() {
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO producto (descripcion, unidad, estado, stock_fisico)
				VALUES ('Tornillo M6', 'caja', 'AGOTADO', 10)
				"""))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_producto_estado");
	}

	private Map<String, Object> insertarProducto(int stockFisico) {
		return jdbc.queryForMap("""
				INSERT INTO producto (descripcion, unidad, stock_fisico)
				VALUES ('Tornillo M6 caja 100', 'caja', ?)
				RETURNING id, codigo
				""", stockFisico);
	}

	private Integer disponible(Object id) {
		return jdbc.queryForObject("SELECT stock_fisico - stock_retenido FROM producto WHERE id = ?", Integer.class, id);
	}

}
