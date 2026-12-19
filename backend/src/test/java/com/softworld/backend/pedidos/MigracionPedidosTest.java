package com.softworld.backend.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.softworld.backend.TestcontainersConfiguration;

/**
 * Comprueba contra PostgreSQL real que la migración V4 (pedidos, líneas, reservas e historial) aplica las reglas de
 * ADR-005 y del contrato. Cada test se deshace al terminar ({@code @Transactional}).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MigracionPedidosTest {

	@Autowired
	JdbcTemplate jdbc;

	private Long usuarioId;
	private Long clienteId;
	private Long productoId;

	@BeforeEach
	void crearDatosDeBase() {
		usuarioId = jdbc.queryForObject("""
				INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash)
				VALUES ('comercial03', 'Comercial 03', 'hash') RETURNING id
				""", Long.class);
		clienteId = jdbc.queryForObject("INSERT INTO cliente (nombre) VALUES ('Talleres Ficticios') RETURNING id",
				Long.class);
		productoId = insertarProducto();
	}

	// --- Pedido ---

	@Test
	void unPedidoNuevoTieneCodigoEstadoInicialYVersionCero() {
		Map<String, Object> pedido = jdbc.queryForMap("""
				SELECT id, codigo, estado, version, fecha_registro FROM pedido WHERE id = ?
				""", insertarPedido(UUID.randomUUID()));

		assertThat(pedido.get("codigo")).isEqualTo("PED-%04d".formatted((Long) pedido.get("id")));
		assertThat(pedido.get("estado")).isEqualTo("PENDIENTE_RESERVA");
		assertThat(pedido.get("version")).isEqualTo(0);
		assertThat(pedido.get("fecha_registro")).isNotNull();
	}

	@Test
	void rechazaUnIdOrigenRepetido() {
		UUID idOrigen = UUID.randomUUID();
		insertarPedido(idOrigen);

		assertThatThrownBy(() -> insertarPedido(idOrigen))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uq_pedido_id_origen");
	}

	@Test
	void rechazaUnPedidoDeUnClienteQueNoExiste() {
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por) VALUES (?, -1, ?)
				""", UUID.randomUUID(), usuarioId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("fk_pedido_cliente");
	}

	@Test
	void rechazaUnEstadoQueNoEstaEnElContrato() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET estado = 'CANCELADO' WHERE id = ?", pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_pedido_estado");
	}

	@Test
	void unPedidoRechazadoGuardaSuMotivo() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatNoException().isThrownBy(() -> jdbc.update("""
				UPDATE pedido SET estado = 'RECHAZADO', motivo = 'Mercancía dañada en almacén' WHERE id = ?
				""", pedidoId));
	}

	@Test
	void rechazaUnPedidoRechazadoSinMotivo() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET estado = 'RECHAZADO' WHERE id = ?", pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_pedido_motivo");
	}

	@Test
	void rechazaUnMotivoDeMenosDeCincoCaracteres() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET estado = 'RECHAZADO', motivo = 'Roto' WHERE id = ?",
				pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_pedido_motivo");
	}

	@Test
	void rechazaUnMotivoEnUnPedidoQueNoEstaRechazado() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET motivo = 'Mercancía dañada' WHERE id = ?", pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_pedido_motivo");
	}

	@Test
	void rechazaInsertarUnPedidoYaConfirmado() {
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por, estado) VALUES (?, ?, ?, 'CONFIRMADO')
				""", UUID.randomUUID(), clienteId, usuarioId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("tg_pedido_estado_inicial");
	}

	@Test
	void rechazaInsertarUnPedidoYaRechazado() {
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por, estado, motivo)
				VALUES (?, ?, ?, 'RECHAZADO', 'Mercancía dañada en almacén')
				""", UUID.randomUUID(), clienteId, usuarioId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("tg_pedido_estado_inicial");
	}

	@Test
	void unPedidoConfirmadoNoPuedePasarARechazado() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		jdbc.update("UPDATE pedido SET estado = 'CONFIRMADO' WHERE id = ?", pedidoId);

		assertThatThrownBy(() -> jdbc.update("""
				UPDATE pedido SET estado = 'RECHAZADO', motivo = 'Mercancía dañada en almacén' WHERE id = ?
				""", pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("tg_pedido_transicion");
	}

	@Test
	void unPedidoConfirmadoNoPuedeVolverAPendiente() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		jdbc.update("UPDATE pedido SET estado = 'CONFIRMADO' WHERE id = ?", pedidoId);

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET estado = 'PENDIENTE_RESERVA' WHERE id = ?", pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("tg_pedido_transicion");
	}

	@Test
	void unPedidoRechazadoNoPuedePasarAConfirmado() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		jdbc.update("UPDATE pedido SET estado = 'RECHAZADO', motivo = 'Mercancía dañada' WHERE id = ?", pedidoId);

		assertThatThrownBy(() -> jdbc.update("UPDATE pedido SET estado = 'CONFIRMADO', motivo = NULL WHERE id = ?",
				pedidoId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("tg_pedido_transicion");
	}

	@Test
	void admiteActualizarUnPedidoConfirmadoSinCambiarSuEstado() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		jdbc.update("UPDATE pedido SET estado = 'CONFIRMADO' WHERE id = ?", pedidoId);

		assertThatNoException().isThrownBy(() -> jdbc.update(
				"UPDATE pedido SET estado = 'CONFIRMADO', fecha_ultimo_cambio = now() WHERE id = ?", pedidoId));
	}

	@Test
	void elCodigoDelPedidoNoSeTruncaConMasDeCuatroCifras() {
		String codigo = jdbc.queryForObject("""
				INSERT INTO pedido (id, id_origen, cliente_id, creado_por)
				OVERRIDING SYSTEM VALUE VALUES (12345, ?, ?, ?)
				RETURNING codigo
				""", String.class, UUID.randomUUID(), clienteId, usuarioId);

		assertThat(codigo).isEqualTo("PED-12345");
	}

	// --- Líneas ---

	// Un test por cada valor: tras un error, PostgreSQL aborta la transacción y la siguiente sentencia fallaría
	// por eso, no por la restricción que queremos comprobar.
	@Test
	void rechazaUnaCantidadDeCero() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarLinea(pedidoId, 1, productoId, 0))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_linea_pedido_cantidad");
	}

	@Test
	void rechazaUnaCantidadDeMasDe9999() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarLinea(pedidoId, 1, productoId, 10_000))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_linea_pedido_cantidad");
	}

	@Test
	void rechazaElMismoProductoDosVecesEnUnPedido() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		insertarLinea(pedidoId, 1, productoId, 10);

		assertThatThrownBy(() -> insertarLinea(pedidoId, 2, productoId, 5))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uq_linea_pedido_producto");
	}

	@Test
	void admiteVariasLineasConProductosDistintos() {
		Long pedidoId = insertarPedido(UUID.randomUUID());
		insertarLinea(pedidoId, 1, productoId, 10);
		insertarLinea(pedidoId, 2, insertarProducto(), 2);

		Integer lineas = jdbc.queryForObject("SELECT count(*) FROM linea_pedido WHERE pedido_id = ?", Integer.class,
				pedidoId);
		assertThat(lineas).isEqualTo(2);
	}

	// --- Reservas ---

	@Test
	void unaReservaNuevaTieneCodigoYEstaPendiente() {
		Long lineaId = insertarLinea(insertarPedido(UUID.randomUUID()), 1, productoId, 10);

		Map<String, Object> reserva = jdbc.queryForMap(
				"INSERT INTO reserva (linea_pedido_id) VALUES (?) RETURNING id, codigo, estado", lineaId);

		assertThat(reserva.get("codigo")).isEqualTo("RES-%04d".formatted((Long) reserva.get("id")));
		assertThat(reserva.get("estado")).isEqualTo("PENDIENTE");
	}

	@Test
	void rechazaUnaSegundaReservaParaLaMismaLinea() {
		Long lineaId = insertarLinea(insertarPedido(UUID.randomUUID()), 1, productoId, 10);
		jdbc.update("INSERT INTO reserva (linea_pedido_id) VALUES (?)", lineaId);

		assertThatThrownBy(() -> jdbc.update("INSERT INTO reserva (linea_pedido_id) VALUES (?)", lineaId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uq_reserva_linea_pedido");
	}

	@Test
	void rechazaUnEstadoDeReservaQueNoEstaEnElContrato() {
		Long lineaId = insertarLinea(insertarPedido(UUID.randomUUID()), 1, productoId, 10);

		assertThatThrownBy(() -> jdbc.update("INSERT INTO reserva (linea_pedido_id, estado) VALUES (?, 'ANULADA')",
				lineaId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_reserva_estado");
	}

	@Test
	void elCodigoDeLaReservaNoSeTruncaConMasDeCuatroCifras() {
		Long lineaId = insertarLinea(insertarPedido(UUID.randomUUID()), 1, productoId, 10);

		String codigo = jdbc.queryForObject("""
				INSERT INTO reserva (id, linea_pedido_id) OVERRIDING SYSTEM VALUE VALUES (12345, ?) RETURNING codigo
				""", String.class, lineaId);

		assertThat(codigo).isEqualTo("RES-12345");
	}

	// --- Historial ---

	@Test
	void registraLasTransicionesDelContrato() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		insertarTransicion(pedidoId, null, "PENDIENTE_RESERVA", "COMERCIAL");
		insertarTransicion(pedidoId, "PENDIENTE_RESERVA", "CONFIRMADO", "ALMACEN");

		Integer transiciones = jdbc.queryForObject("SELECT count(*) FROM transicion WHERE pedido_id = ?", Integer.class,
				pedidoId);
		assertThat(transiciones).isEqualTo(2);
	}

	@Test
	void elHistorialRechazaUnaTransicionDesdeUnEstadoFinal() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarTransicion(pedidoId, "CONFIRMADO", "RECHAZADO", "ALMACEN"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_transicion_permitida");
	}

	@Test
	void elHistorialRechazaUnaCreacionDirectaEnConfirmado() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarTransicion(pedidoId, null, "CONFIRMADO", "COMERCIAL"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_transicion_permitida");
	}

	@Test
	void elHistorialRechazaUnaCreacionConRolAlmacen() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarTransicion(pedidoId, null, "PENDIENTE_RESERVA", "ALMACEN"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_transicion_permitida");
	}

	@Test
	void elHistorialRechazaUnaConfirmacionConRolComercial() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarTransicion(pedidoId, "PENDIENTE_RESERVA", "CONFIRMADO", "COMERCIAL"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_transicion_permitida");
	}

	@Test
	void elHistorialRechazaUnRechazoConRolComercial() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> insertarTransicion(pedidoId, "PENDIENTE_RESERVA", "RECHAZADO", "COMERCIAL"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_transicion_permitida");
	}

	@Test
	void exigeElCorrelationIdEnCadaTransicion() {
		Long pedidoId = insertarPedido(UUID.randomUUID());

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO transicion (pedido_id, estado_nuevo, usuario_id, rol)
				VALUES (?, 'PENDIENTE_RESERVA', ?, 'COMERCIAL')
				""", pedidoId, usuarioId))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("correlation_id");
	}

	// --- Ayudas ---

	private Long insertarProducto() {
		return jdbc.queryForObject("""
				INSERT INTO producto (descripcion, unidad, stock_fisico)
				VALUES ('Producto ficticio', 'ud', 100) RETURNING id
				""", Long.class);
	}

	private Long insertarPedido(UUID idOrigen) {
		return jdbc.queryForObject("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por) VALUES (?, ?, ?) RETURNING id
				""", Long.class, idOrigen, clienteId, usuarioId);
	}

	private Long insertarLinea(Long pedidoId, int numero, Long producto, int cantidad) {
		return jdbc.queryForObject("""
				INSERT INTO linea_pedido (pedido_id, numero, producto_id, cantidad) VALUES (?, ?, ?, ?) RETURNING id
				""", Long.class, pedidoId, numero, producto, cantidad);
	}

	private void insertarTransicion(Long pedidoId, String anterior, String nuevo, String rol) {
		jdbc.update("""
				INSERT INTO transicion (pedido_id, estado_anterior, estado_nuevo, usuario_id, rol, correlation_id)
				VALUES (?, ?, ?, ?, ?, ?)
				""", pedidoId, anterior, nuevo, usuarioId, rol, UUID.randomUUID());
	}

}
