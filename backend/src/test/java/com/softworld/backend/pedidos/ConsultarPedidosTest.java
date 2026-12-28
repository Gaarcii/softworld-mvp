package com.softworld.backend.pedidos;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.softworld.backend.TestcontainersConfiguration;

/**
 * Especificación de {@code GET /pedidos}, {@code GET /pedidos/{id}} y {@code GET /pedidos/{id}/historial} (contrato §7.6
 * y §4.3, prueba PC-11).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class ConsultarPedidosTest {

	private static final String RUTA = "/api/v1/pedidos";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	private String comercial;
	private String otroComercial;
	private String almacen;
	private String cliente;
	private String otroCliente;
	private String tornillo;
	private String tuerca;

	@BeforeEach
	void crearDatosDeBase() {
		comercial = insertarUsuario("comercial03");
		otroComercial = insertarUsuario("comercial04");
		almacen = insertarUsuario("almacen01");
		cliente = insertarCliente("Talleres Ficticios");
		otroCliente = insertarCliente("Suministros Inventados");
		tornillo = insertarProducto();
		tuerca = insertarProducto();
	}

	// --- Detalle ---

	@Test
	void detalle_devuelveElPedidoCompleto() throws Exception {
		String pedido = insertarPedido(comercial, cliente, "2026-12-18T09:15:01Z");
		// Al revés, para comprobar que se ordenan por número y no por cómo se guardaron.
		insertarLinea(pedido, 2, tuerca, 4);
		insertarLinea(pedido, 1, tornillo, 10);

		consultar(comercial, "COMERCIAL", "/" + pedido)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(pedido))
				.andExpect(jsonPath("$.clienteId").value(cliente))
				.andExpect(jsonPath("$.clienteNombre").value("Talleres Ficticios"))
				.andExpect(jsonPath("$.estado").value("PENDIENTE_RESERVA"))
				.andExpect(jsonPath("$.creadoPor").value(comercial))
				.andExpect(jsonPath("$.fechaRegistro").value("2026-12-18T09:15:01Z"))
				.andExpect(jsonPath("$.motivo").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.lineas[*].numero", contains(1, 2)))
				.andExpect(jsonPath("$.lineas[*].productoId", contains(tornillo, tuerca)))
				.andExpect(jsonPath("$.lineas[*].cantidad", contains(10, 4)))
				.andExpect(jsonPath("$.lineas[0].reserva.id").isNotEmpty())
				.andExpect(jsonPath("$.lineas[*].reserva.estado", contains("PENDIENTE", "PENDIENTE")));
	}

	@Test
	void detalle_unPedidoRechazadoLlevaElMotivo() throws Exception {
		String pedido = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:15:01Z");
		rechazar(pedido, "Mercancía dañada en almacén");

		consultar(comercial, "COMERCIAL", "/" + pedido)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("RECHAZADO"))
				.andExpect(jsonPath("$.motivo").value("Mercancía dañada en almacén"));
	}

	/** Un cliente o un producto dados de baja después no impiden ver el pedido. */
	@Test
	void detalle_seVeAunqueElClienteYElProductoEstenInactivos() throws Exception {
		String pedido = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:15:01Z");
		jdbc.update("UPDATE cliente SET estado = 'INACTIVO'");
		jdbc.update("UPDATE producto SET estado = 'INACTIVO'");

		consultar(comercial, "COMERCIAL", "/" + pedido)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.clienteId").value(cliente))
				.andExpect(jsonPath("$.lineas[0].productoId").value(tornillo));
	}

	// --- Historial ---

	@Test
	void historial_devuelveLosCambiosEnOrden() throws Exception {
		String pedido = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:15:01Z");
		insertarTransicion(pedido, null, "PENDIENTE_RESERVA", comercial, "COMERCIAL", "2026-12-18T09:15:01Z", null);
		insertarTransicion(pedido, "PENDIENTE_RESERVA", "RECHAZADO", almacen, "ALMACEN", "2026-12-18T10:02:40Z",
				"Mercancía dañada en almacén");

		consultar(comercial, "COMERCIAL", "/" + pedido + "/historial")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0]").value(hasKey("estadoAnterior")))
				.andExpect(jsonPath("$[0].estadoAnterior").isEmpty())
				.andExpect(jsonPath("$[0].estadoNuevo").value("PENDIENTE_RESERVA"))
				.andExpect(jsonPath("$[0].usuarioId").value(comercial))
				.andExpect(jsonPath("$[0].rol").value("COMERCIAL"))
				.andExpect(jsonPath("$[0].fecha").value("2026-12-18T09:15:01Z"))
				.andExpect(jsonPath("$[0].motivo").doesNotHaveJsonPath())
				.andExpect(jsonPath("$[0].correlationId").isNotEmpty())
				.andExpect(jsonPath("$[1].estadoAnterior").value("PENDIENTE_RESERVA"))
				.andExpect(jsonPath("$[1].estadoNuevo").value("RECHAZADO"))
				.andExpect(jsonPath("$[1].usuarioId").value(almacen))
				.andExpect(jsonPath("$[1].motivo").value("Mercancía dañada en almacén"));
	}

	// --- Quién ve qué (§4.3) ---

	/** PC-11: la respuesta es la misma que para un pedido que no existe. */
	@ParameterizedTest
	@ValueSource(strings = { "", "/historial" })
	void permisos_unPedidoAjenoEsComoSiNoExistiera(String sufijo) throws Exception {
		String ajeno = insertarPedidoConLinea(otroComercial, cliente, "2026-12-18T09:15:01Z");

		comprobarError(consultar(comercial, "COMERCIAL", "/" + ajeno + sufijo), 404, "PEDIDO_NO_ENCONTRADO");
		comprobarError(consultar(comercial, "COMERCIAL", "/PED-999999" + sufijo), 404, "PEDIDO_NO_ENCONTRADO");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ALMACEN", "ADMINISTRACION", "SOPORTE" })
	void permisos_losDemasRolesVenLosPedidosDeTodos(String rol) throws Exception {
		String uno = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:15:01Z");
		String otro = insertarPedidoConLinea(otroComercial, cliente, "2026-12-18T09:16:01Z");

		consultar(almacen, rol, "").andExpect(jsonPath("$.contenido[*].id", containsInAnyOrder(uno, otro)));
		consultar(almacen, rol, "/" + uno).andExpect(status().isOk());
		consultar(almacen, rol, "/" + uno + "/historial").andExpect(status().isOk());
	}

	@Test
	void permisos_elComercialSoloListaLosSuyos() throws Exception {
		String suyo = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:15:01Z");
		String ajeno = insertarPedidoConLinea(otroComercial, cliente, "2026-12-18T09:16:01Z");

		consultar(comercial, "COMERCIAL", "")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", contains(suyo)))
				.andExpect(jsonPath("$.totalElementos").value(1));
		consultar(comercial, "COMERCIAL", "?idOrigen=" + idOrigen(ajeno))
				.andExpect(jsonPath("$.contenido", empty()));
	}

	/** Manda el permiso más amplio. */
	@Test
	void permisos_quienEsComercialYAlmacenVeTodos() throws Exception {
		String ajeno = insertarPedidoConLinea(otroComercial, cliente, "2026-12-18T09:15:01Z");

		mvc.perform(get(RUTA + "/" + ajeno).with(jwt().jwt(token -> token.subject(comercial))
				.authorities(permisos("COMERCIAL", "ALMACEN")))).andExpect(status().isOk());
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "/PED-0001", "/PED-0001/historial" })
	void permisos_operacionNoPuedeYSinTokenTampoco(String ruta) throws Exception {
		comprobarError(consultar(almacen, "OPERACION", ruta), 403, "ACCESO_DENEGADO");
		comprobarError(mvc.perform(get(RUTA + ruta)), 401, "NO_AUTENTICADO");
	}

	// --- Lista ---

	@Test
	void lista_devuelveUnResumenDeCadaPedido() throws Exception {
		String pedido = insertarPedido(comercial, cliente, "2026-12-18T09:15:01Z");
		insertarLinea(pedido, 1, tornillo, 10);
		insertarLinea(pedido, 2, tuerca, 4);

		consultar(comercial, "COMERCIAL", "")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].id").value(pedido))
				.andExpect(jsonPath("$.contenido[0].clienteId").value(cliente))
				.andExpect(jsonPath("$.contenido[0].clienteNombre").value("Talleres Ficticios"))
				.andExpect(jsonPath("$.contenido[0].estado").value("PENDIENTE_RESERVA"))
				.andExpect(jsonPath("$.contenido[0].numeroLineas").value(2))
				.andExpect(jsonPath("$.contenido[0].fechaRegistro").value("2026-12-18T09:15:01Z"))
				.andExpect(jsonPath("$.contenido[0].lineas").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.pagina").value(0))
				.andExpect(jsonPath("$.tamano").value(20));
	}

	@Test
	void lista_primeroLoRecienteSalvoEnLaBandejaDelAlmacen() throws Exception {
		String antiguo = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");
		String reciente = insertarPedidoConLinea(comercial, cliente, "2026-12-19T09:00:00Z");
		String rechazado = insertarPedidoConLinea(comercial, cliente, "2026-12-20T09:00:00Z");
		rechazar(rechazado, "Mercancía dañada");

		consultar(almacen, "ALMACEN", "")
				.andExpect(jsonPath("$.contenido[*].id", contains(rechazado, reciente, antiguo)));
		consultar(almacen, "ALMACEN", "?estado=PENDIENTE_RESERVA")
				.andExpect(jsonPath("$.contenido[*].id", contains(antiguo, reciente)));
	}

	@Test
	void lista_conLaMismaFechaNoRepiteNiPierdePedidosEntrePaginas() throws Exception {
		String primero = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");
		String segundo = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");
		String tercero = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");

		consultar(almacen, "ALMACEN", "?tamano=2")
				.andExpect(jsonPath("$.contenido[*].id", contains(tercero, segundo)))
				.andExpect(jsonPath("$.totalElementos").value(3))
				.andExpect(jsonPath("$.totalPaginas").value(2));
		consultar(almacen, "ALMACEN", "?tamano=2&pagina=1")
				.andExpect(jsonPath("$.contenido[*].id", contains(primero)));
	}

	@Test
	void lista_filtraPorClienteYPorIdOrigen() throws Exception {
		String uno = insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");
		String otro = insertarPedidoConLinea(comercial, otroCliente, "2026-12-19T09:00:00Z");

		consultar(comercial, "COMERCIAL", "?clienteId=" + cliente)
				.andExpect(jsonPath("$.contenido[*].id", contains(uno)));
		consultar(comercial, "COMERCIAL", "?idOrigen=" + idOrigen(otro))
				.andExpect(jsonPath("$.contenido[*].id", contains(otro)));
		consultar(comercial, "COMERCIAL", "?clienteId=" + cliente + "&idOrigen=" + idOrigen(otro))
				.andExpect(jsonPath("$.contenido", empty()));
	}

	@Test
	void lista_sinResultadosDevuelveUnaPaginaVacia() throws Exception {
		insertarPedidoConLinea(comercial, cliente, "2026-12-18T09:00:00Z");

		for (String filtro : new String[] { "?clienteId=CLI-999999", "?idOrigen=" + UUID.randomUUID() }) {
			consultar(almacen, "ALMACEN", filtro)
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.contenido", empty()))
					.andExpect(jsonPath("$.totalElementos").value(0))
					.andExpect(jsonPath("$.totalPaginas").value(0));
		}
	}

	@Test
	void lista_elRangoIncluyeDesdeYExcluyeHasta() throws Exception {
		String dia18 = insertarPedidoConLinea(comercial, cliente, "2026-12-18T00:00:00Z");
		String dia19 = insertarPedidoConLinea(comercial, cliente, "2026-12-19T00:00:00Z");

		consultar(almacen, "ALMACEN", "?desde=2026-12-18T00:00:00Z&hasta=2026-12-19T00:00:00Z")
				.andExpect(jsonPath("$.contenido[*].id", contains(dia18)));
		consultar(almacen, "ALMACEN", "?desde=2026-12-19T00:00:00Z")
				.andExpect(jsonPath("$.contenido[*].id", contains(dia19)));
		consultar(almacen, "ALMACEN", "?hasta=2026-12-19T00:00:00Z")
				.andExpect(jsonPath("$.contenido[*].id", contains(dia18)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "estado=ENVIADO", "idOrigen=no-es-un-uuid", "desde=ayer", "pagina=-1", "tamano=0",
			"tamano=101", "desde=2026-12-19T00:00:00Z&hasta=2026-12-18T00:00:00Z" })
	void lista_rechazaFiltrosIncorrectos(String filtro) throws Exception {
		comprobarError(consultar(almacen, "ALMACEN", "?" + filtro), 400, "PARAMETRO_NO_VALIDO");
	}

	// --- Ayudas: peticiones ---

	private ResultActions consultar(String usuario, String rol, String ruta) throws Exception {
		return mvc.perform(get(RUTA + ruta)
				.with(jwt().jwt(token -> token.subject(usuario)).authorities(permisos(rol))));
	}

	private static GrantedAuthority[] permisos(String... roles) {
		return Arrays.stream(roles).map(rol -> new SimpleGrantedAuthority("ROLE_" + rol))
				.toArray(GrantedAuthority[]::new);
	}

	private static void comprobarError(ResultActions respuesta, int estado, String codigo) throws Exception {
		respuesta
				.andExpect(status().is(estado))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.codigo").value(codigo))
				.andExpect(jsonPath("$.correlationId").isNotEmpty())
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

	// --- Ayudas: base de datos ---

	private String insertarUsuario(String nombreUsuario) {
		return jdbc.queryForObject("""
				INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash)
				VALUES (?, 'Usuario ficticio', 'hash') RETURNING codigo
				""", String.class, nombreUsuario);
	}

	private String insertarCliente(String nombre) {
		return jdbc.queryForObject("INSERT INTO cliente (nombre, estado) VALUES (?, 'ACTIVO') RETURNING codigo",
				String.class, nombre);
	}

	private String insertarProducto() {
		return jdbc.queryForObject("""
				INSERT INTO producto (descripcion, unidad, estado, stock_fisico)
				VALUES ('Producto ficticio', 'ud', 'ACTIVO', 50) RETURNING codigo
				""", String.class);
	}

	private String insertarPedidoConLinea(String usuario, String cliente, String fecha) {
		String pedido = insertarPedido(usuario, cliente, fecha);
		insertarLinea(pedido, 1, tornillo, 1);
		return pedido;
	}

	private String insertarPedido(String usuario, String cliente, String fecha) {
		return jdbc.queryForObject("""
				INSERT INTO pedido (id_origen, cliente_id, creado_por, fecha_registro)
				VALUES (gen_random_uuid(), (SELECT id FROM cliente WHERE codigo = ?),
				        (SELECT id FROM usuario WHERE codigo = ?), ?::timestamptz)
				RETURNING codigo
				""", String.class, cliente, usuario, fecha);
	}

	private void insertarLinea(String pedido, int numero, String producto, int cantidad) {
		jdbc.update("""
				WITH linea AS (
				    INSERT INTO linea_pedido (pedido_id, numero, producto_id, cantidad)
				    VALUES ((SELECT id FROM pedido WHERE codigo = ?), ?, (SELECT id FROM producto WHERE codigo = ?), ?)
				    RETURNING id
				)
				INSERT INTO reserva (linea_pedido_id) SELECT id FROM linea
				""", pedido, numero, producto, cantidad);
	}

	private void insertarTransicion(String pedido, String anterior, String nuevo, String usuario, String rol,
			String fecha, String motivo) {
		jdbc.update("""
				INSERT INTO transicion (pedido_id, estado_anterior, estado_nuevo, usuario_id, rol, fecha, motivo, correlation_id)
				VALUES ((SELECT id FROM pedido WHERE codigo = ?), ?, ?, (SELECT id FROM usuario WHERE codigo = ?), ?,
				        ?::timestamptz, ?, gen_random_uuid())
				""", pedido, anterior, nuevo, usuario, rol, fecha, motivo);
	}

	private void rechazar(String pedido, String motivo) {
		jdbc.update("UPDATE pedido SET estado = 'RECHAZADO', motivo = ? WHERE codigo = ?", motivo, pedido);
	}

	private String idOrigen(String pedido) {
		return jdbc.queryForObject("SELECT id_origen::text FROM pedido WHERE codigo = ?", String.class, pedido);
	}

}
