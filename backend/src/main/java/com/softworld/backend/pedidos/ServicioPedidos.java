package com.softworld.backend.pedidos;

import com.softworld.backend.acceso.Rol;
import com.softworld.backend.acceso.ServicioAcceso;
import com.softworld.backend.catalogo.ProductoParaPedido;
import com.softworld.backend.catalogo.ServicioProductos;
import com.softworld.backend.clientes.ClienteParaPedido;
import com.softworld.backend.clientes.ServicioClientes;
import com.softworld.backend.compartido.error.CampoNoValido;
import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.FiltroCorrelacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Creación de pedidos (HU-01, contrato §7.5 y §9.1).
 */
@Service
class ServicioPedidos {

    private static final Logger log = LoggerFactory.getLogger(ServicioPedidos.class);

    private final PedidoRepositorio pedidos;
    private final TransicionRepositorio transiciones;
    private final ServicioClientes clientes;
    private final ServicioAcceso acceso;
    private final ServicioProductos productos;
    private final Clock reloj;
    private final TransactionTemplate transaccion;

    ServicioPedidos(PedidoRepositorio pedidos, TransicionRepositorio transiciones, ServicioClientes clientes,
                    ServicioAcceso acceso, ServicioProductos productos, Clock reloj, TransactionTemplate transaccion) {
        this.pedidos = pedidos;
        this.transiciones = transiciones;
        this.clientes = clientes;
        this.acceso = acceso;
        this.productos = productos;
        this.reloj = reloj;
        this.transaccion = transaccion;
    }

    /**
     * Crea el pedido o, si ya existía con ese {@code idOrigen}, devuelve el que hay.
     *
     * <p>La transacción se abre a mano, y no con {@code @Transactional}, porque puede hacer falta una segunda: si dos
     * envíos iguales llegan a la vez, el {@code UNIQUE} de {@code id_origen} rechaza uno y su transacción ya no sirve.
     * Al repetirlo, encuentra el pedido que creó el otro.
     */
    ResultadoCreacion crear(PeticionPedido peticion, String codigoUsuario) {
        comprobarProductosSinRepetir(peticion);

        ResultadoCreacion resultado;
        try {
            resultado = crearEnTransaccion(peticion, codigoUsuario);
        } catch (DataIntegrityViolationException e) {
            resultado = crearEnTransaccion(peticion, codigoUsuario);
        }

        PedidoCompleto pedido = resultado.pedido();
        if (resultado.nuevo()) {
            log.info("PEDIDO_CREADO pedidoId={} idOrigen={} estadoNuevo={} usuarioId={} rol={}",
                    pedido.id(), pedido.idOrigen(), pedido.estado(), codigoUsuario, Rol.COMERCIAL);
        } else {
            log.info("REENVIO_ABSORBIDO pedidoId={} idOrigen={} usuarioId={} rol={}",
                    pedido.id(), pedido.idOrigen(), codigoUsuario, Rol.COMERCIAL);
        }
        return resultado;
    }

    private ResultadoCreacion crearEnTransaccion(PeticionPedido peticion, String codigoUsuario) {
        return transaccion.execute(estado -> crearODevolver(peticion, codigoUsuario));
    }

    private ResultadoCreacion crearODevolver(PeticionPedido peticion, String codigoUsuario) {
        Long usuarioId = acceso.buscarId(codigoUsuario);

        // Antes que el resto de reglas: un pedido ya aceptado se devuelve aunque después cambien el cliente o el stock.
        Optional<Pedido> existente = pedidos.findByIdOrigen(UUID.fromString(peticion.idOrigen()));
        if (existente.isPresent()) {
            return new ResultadoCreacion(devolverExistente(existente.get(), peticion, usuarioId, codigoUsuario), false);
        }
        return new ResultadoCreacion(crearNuevo(peticion, usuarioId, codigoUsuario), true);
    }

    private PedidoCompleto crearNuevo(PeticionPedido peticion, Long usuarioId, String codigoUsuario) {
        ClienteParaPedido cliente = clientes.buscarParaPedido(peticion.clienteId())
                .filter(ClienteParaPedido::activo)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.CLIENTE_NO_VALIDO,
                        "Este cliente no existe o está inactivo. Elige otro cliente para el pedido."));

        List<ProductoParaPedido> encontrados = productos.buscarParaPedido(peticion.codigosDeProducto());
        boolean faltaAlguno = encontrados.size() < peticion.lineas().size();
        boolean hayInactivos = encontrados.stream().anyMatch(producto -> !producto.activo());
        if (faltaAlguno || hayInactivos) {
            throw new ErrorDeNegocio(CodigoError.PRODUCTO_NO_VALIDO,
                    "Hay productos que no existen o están inactivos. Quítalos del pedido y vuelve a enviarlo.");
        }

        // PostgreSQL guarda microsegundos: sin recortar, un reenvío no devolvería la misma fecha.
        Instant ahora = reloj.instant().truncatedTo(ChronoUnit.MICROS);
        Pedido pedido = new Pedido(UUID.fromString(peticion.idOrigen()), cliente.id(), usuarioId,
                peticion.fechaCreacionCliente(), ahora);

        Map<String, Long> idPorCodigo = agruparIdPorCodigo(encontrados);
        for (PeticionPedido.Linea linea : peticion.lineas()) {
            pedido.anadirLinea(idPorCodigo.get(linea.productoId()), linea.cantidad());
        }

        // Antes de retener el stock: así, dos envíos iguales chocan aquí y no compiten por las mismas unidades.
        pedidos.save(pedido);

        retenerStock(peticion, idPorCodigo, codigoUsuario);

        transiciones.save(new Transicion(pedido.getId(), null, pedido.getEstado(), usuarioId, Rol.COMERCIAL,
                pedido.getFechaRegistro(), null, UUID.fromString(MDC.get(FiltroCorrelacion.MDC_CORRELATION_ID))));

        return aRespuesta(pedido, cliente, encontrados, codigoUsuario);
    }

    private void retenerStock(PeticionPedido peticion, Map<String, Long> idPorCodigo, String codigoUsuario) {
        // Siempre en el mismo orden: si no, dos pedidos con los mismos productos podrían bloquearse entre sí.
        List<PeticionPedido.Linea> ordenadas = peticion.lineas().stream()
                .sorted(Comparator.comparing(PeticionPedido.Linea::productoId))
                .toList();

        // Se prueban todas antes de fallar, para que el comercial pueda corregirlas de una vez.
        List<LineaSinStock> sinStock = new ArrayList<>();
        for (PeticionPedido.Linea linea : ordenadas) {
            Long productoId = idPorCodigo.get(linea.productoId());
            boolean retenido = productos.retener(productoId, linea.cantidad());
            if (!retenido) {
                sinStock.add(new LineaSinStock(linea.productoId(), linea.cantidad(),
                        productos.consultarDisponible(productoId)));
            }
        }
        if (!sinStock.isEmpty()) {
            log.warn("STOCK_INSUFICIENTE idOrigen={} usuarioId={} lineas={}", peticion.idOrigen(), codigoUsuario,
                    sinStock.size());
            String cuantos = sinStock.size() == 1 ? "1 producto" : sinStock.size() + " productos";
            throw new ErrorDeNegocio(CodigoError.STOCK_INSUFICIENTE,
                    "No hay unidades suficientes de " + cuantos
                            + ". Reduce la cantidad o quita la línea y vuelve a enviar el pedido.",
                    Map.of("lineas", sinStock));
        }
    }

    /**
     * Es un reenvío si coinciden el usuario, el cliente, los productos y las cantidades (contrato §9.1). No se mira si el
     * cliente o los productos siguen activos.
     */
    private PedidoCompleto devolverExistente(Pedido pedido, PeticionPedido peticion, Long usuarioId,
                                             String codigoUsuario) {
        Optional<ClienteParaPedido> mismoCliente = clientes.buscarParaPedido(peticion.clienteId())
                .filter(cliente -> cliente.id().equals(pedido.getClienteId()));
        List<ProductoParaPedido> encontrados = productos.buscarParaPedido(peticion.codigosDeProducto());
        boolean mismoUsuario = pedido.getCreadoPor().equals(usuarioId);

        if (!mismoUsuario || mismoCliente.isEmpty() || !tieneLasMismasLineas(pedido, peticion, encontrados)) {
            log.error("ID_ORIGEN_REUTILIZADO idOrigen={} usuarioId={}", pedido.getIdOrigen(), codigoUsuario);
            // Sin datos del pedido existente: puede ser de otra persona.
            throw new ErrorDeNegocio(CodigoError.ID_ORIGEN_REUTILIZADO,
                    "Este envío no coincide con el pedido que ya se registró. Avisa a soporte para que lo revise.");
        }
        return aRespuesta(pedido, mismoCliente.get(), encontrados, codigoUsuario);
    }

    private static boolean tieneLasMismasLineas(Pedido pedido, PeticionPedido peticion,
                                                List<ProductoParaPedido> encontrados) {
        if (encontrados.size() < peticion.lineas().size()) {
            return false;
        }
        Map<String, Long> idPorCodigo = agruparIdPorCodigo(encontrados);
        // Se comparan como mapas porque el orden de las líneas no cuenta.
        Map<Long, Integer> pedidas = peticion.lineas().stream()
                .collect(Collectors.toMap(linea -> idPorCodigo.get(linea.productoId()), PeticionPedido.Linea::cantidad));
        Map<Long, Integer> guardadas = pedido.getLineas().stream()
                .collect(Collectors.toMap(LineaPedido::getProductoId, LineaPedido::getCantidad));
        return pedidas.equals(guardadas);
    }

    /**
     * Parte de la regla 2 del contrato (§7.5). Lo demás lo comprueban las anotaciones de {@link PeticionPedido}.
     */
    private static void comprobarProductosSinRepetir(PeticionPedido peticion) {
        List<String> codigos = peticion.codigosDeProducto();
        if (new HashSet<>(codigos).size() < codigos.size()) {
            CampoNoValido error = new CampoNoValido("lineas",
                    "Hay un producto repetido. Déjalo en una sola línea con la cantidad total");
            throw new ErrorDeNegocio(CodigoError.DATOS_NO_VALIDOS, "Revisa los campos marcados y vuelve a intentarlo.",
                    Map.of("errores", List.of(error)));
        }
    }

    private static Map<String, Long> agruparIdPorCodigo(List<ProductoParaPedido> encontrados) {
        return encontrados.stream().collect(Collectors.toMap(ProductoParaPedido::codigo, ProductoParaPedido::id));
    }

    /**
     * Cambia los ids internos por códigos públicos (ADR-005).
     */
    private static PedidoCompleto aRespuesta(Pedido pedido, ClienteParaPedido cliente,
                                             List<ProductoParaPedido> encontrados, String codigoUsuario) {
        Map<Long, String> codigoPorId = encontrados.stream()
                .collect(Collectors.toMap(ProductoParaPedido::id, ProductoParaPedido::codigo));

        List<PedidoCompleto.Linea> lineas = pedido.getLineas().stream()
                .map(linea -> {
                    Reserva reserva = linea.getReserva();
                    return new PedidoCompleto.Linea(linea.getNumero(), codigoPorId.get(linea.getProductoId()),
                            linea.getCantidad(),
                            new PedidoCompleto.ReservaDeLinea(reserva.getCodigo(), reserva.getEstado()));
                })
                .toList();

        return new PedidoCompleto(pedido.getCodigo(), pedido.getIdOrigen(), cliente.codigo(), cliente.nombre(),
                pedido.getEstado(), lineas, codigoUsuario, pedido.getFechaCreacionCliente(), pedido.getFechaRegistro(),
                pedido.getFechaUltimoCambio(), pedido.getMotivo(), pedido.getVersion());
    }

}
