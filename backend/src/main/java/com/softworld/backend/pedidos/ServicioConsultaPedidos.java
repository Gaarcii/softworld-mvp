package com.softworld.backend.pedidos;

import com.softworld.backend.acceso.ServicioAcceso;
import com.softworld.backend.catalogo.ProductoParaPedido;
import com.softworld.backend.catalogo.ServicioProductos;
import com.softworld.backend.clientes.ClienteParaPedido;
import com.softworld.backend.clientes.ServicioClientes;
import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.Pagina;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Consulta de pedidos (contrato §7.6): lista, detalle e historial.
 *
 * <p>En los tres métodos, {@code verTodos} indica si el usuario ve los pedidos de cualquiera. Si es {@code false}, solo ve
 * los suyos y los demás no existen para él (§4.3).
 */
@Service
@Transactional(readOnly = true)
class ServicioConsultaPedidos {

    /**
     * El id desempata: sin él, dos pedidos con la misma fecha podrían repetirse o faltar entre páginas.
     */
    private static final Sort ANTIGUOS_PRIMERO = Sort.by("fechaRegistro", "id");

    private final PedidoRepositorio pedidos;
    private final TransicionRepositorio transiciones;
    private final ServicioClientes clientes;
    private final ServicioAcceso acceso;
    private final ServicioProductos productos;

    ServicioConsultaPedidos(PedidoRepositorio pedidos, TransicionRepositorio transiciones, ServicioClientes clientes,
                            ServicioAcceso acceso, ServicioProductos productos) {
        this.pedidos = pedidos;
        this.transiciones = transiciones;
        this.clientes = clientes;
        this.acceso = acceso;
        this.productos = productos;
    }

    Pagina<ResumenPedido> listar(FiltroPedidos filtro, int pagina, int tamano, String codigoUsuario,
                                 boolean verTodos) {
        if (filtro.desde() != null && filtro.hasta() != null && !filtro.desde().isBefore(filtro.hasta())) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO,
                    "La fecha inicial tiene que ser anterior a la final. Cambia las fechas y vuelve a buscar.");
        }

        Long soloDe = verTodos ? null : acceso.buscarId(codigoUsuario);

        Long clienteId = null;
        if (filtro.clienteId() != null) {
            Optional<ClienteParaPedido> cliente = clientes.buscarParaPedido(filtro.clienteId());
            if (cliente.isEmpty()) {
                return new Pagina<>(List.of(), pagina, tamano, 0, 0);
            }
            clienteId = cliente.get().id();
        }

        // El almacén atiende primero lo que lleva más tiempo esperando. En el resto de listas interesa lo último.
        Sort orden = filtro.estado() == EstadoPedido.PENDIENTE_RESERVA ? ANTIGUOS_PRIMERO : ANTIGUOS_PRIMERO.descending();
        Page<Pedido> encontrados = pedidos.findAll(cumplen(filtro, clienteId, soloDe),
                PageRequest.of(pagina, tamano, orden));

        return aResumenes(encontrados);
    }

    PedidoCompleto ver(String codigo, String codigoUsuario, boolean verTodos) {
        Pedido pedido = buscarVisible(codigo, codigoUsuario, verTodos);

        ClienteParaPedido cliente = clientes.buscarPorIds(Set.of(pedido.getClienteId())).getFirst();
        Set<Long> idsDeProducto = pedido.getLineas().stream()
                .map(LineaPedido::getProductoId)
                .collect(Collectors.toSet());
        List<ProductoParaPedido> productosDelPedido = productos.buscarPorIds(idsDeProducto);
        String creadoPor = acceso.buscarCodigos(Set.of(pedido.getCreadoPor())).get(pedido.getCreadoPor());

        return PedidoCompleto.de(pedido, cliente, productosDelPedido, creadoPor);
    }

    /**
     * Del cambio más antiguo al más reciente.
     */
    List<CambioDeEstado> verHistorial(String codigo, String codigoUsuario, boolean verTodos) {
        Pedido pedido = buscarVisible(codigo, codigoUsuario, verTodos);

        List<Transicion> cambios = transiciones.findByPedidoIdOrderById(pedido.getId());
        Map<Long, String> usuarioPorId = acceso.buscarCodigos(
                cambios.stream().map(Transicion::getUsuarioId).collect(Collectors.toSet()));

        return cambios.stream()
                .map(cambio -> new CambioDeEstado(cambio.getEstadoAnterior(), cambio.getEstadoNuevo(),
                        usuarioPorId.get(cambio.getUsuarioId()), cambio.getRol(), cambio.getFecha(), cambio.getMotivo(),
                        cambio.getCorrelationId()))
                .toList();
    }

    /**
     * Un pedido ajeno da el mismo error que uno que no existe: así nadie averigua qué pedidos hay probando códigos.
     */
    private Pedido buscarVisible(String codigo, String codigoUsuario, boolean verTodos) {
        Long soloDe = verTodos ? null : acceso.buscarId(codigoUsuario);

        return pedidos.buscarConLineas(codigo)
                .filter(pedido -> soloDe == null || pedido.getCreadoPor().equals(soloDe))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.PEDIDO_NO_ENCONTRADO,
                        "No encontramos ese pedido. Comprueba el código o búscalo en la lista."));
    }

    private static Specification<Pedido> cumplen(FiltroPedidos filtro, Long clienteId, Long soloDe) {
        return (pedido, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (soloDe != null) {
                condiciones.add(cb.equal(pedido.get("creadoPor"), soloDe));
            }
            if (clienteId != null) {
                condiciones.add(cb.equal(pedido.get("clienteId"), clienteId));
            }
            if (filtro.estado() != null) {
                condiciones.add(cb.equal(pedido.get("estado"), filtro.estado()));
            }
            if (filtro.idOrigen() != null) {
                condiciones.add(cb.equal(pedido.get("idOrigen"), filtro.idOrigen()));
            }
            if (filtro.desde() != null) {
                condiciones.add(cb.greaterThanOrEqualTo(pedido.get("fechaRegistro"), filtro.desde()));
            }
            if (filtro.hasta() != null) {
                condiciones.add(cb.lessThan(pedido.get("fechaRegistro"), filtro.hasta()));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
    }

    /**
     * Los clientes y el número de líneas se piden de una vez para toda la página, no pedido a pedido.
     */
    private Pagina<ResumenPedido> aResumenes(Page<Pedido> encontrados) {
        Map<Long, ClienteParaPedido> clientePorId = clientes.buscarPorIds(
                        encontrados.stream().map(Pedido::getClienteId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(ClienteParaPedido::id, cliente -> cliente));
        Map<Long, Long> lineasPorPedido = pedidos.contarLineas(encontrados.stream().map(Pedido::getId).toList())
                .stream()
                .collect(Collectors.toMap(LineasPorPedido::pedidoId, LineasPorPedido::lineas));

        return Pagina.de(encontrados, pedido -> {
            ClienteParaPedido cliente = clientePorId.get(pedido.getClienteId());
            return new ResumenPedido(pedido.getCodigo(), cliente.codigo(), cliente.nombre(), pedido.getEstado(),
                    lineasPorPedido.getOrDefault(pedido.getId(), 0L), pedido.getFechaRegistro());
        });
    }

}
