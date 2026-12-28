package com.softworld.backend.pedidos;

import com.softworld.backend.compartido.web.Pagina;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Pedidos (contrato §7.5 y §7.6). Cada operación declara su rol (§4.3).
 */
@RestController
@RequestMapping("/pedidos")
class ControladorPedidos {

    private static final String PUEDEN_CONSULTAR = "hasAnyRole('COMERCIAL', 'ALMACEN', 'ADMINISTRACION', 'SOPORTE')";

    /**
     * Quien no tenga ninguno de estos permisos solo ve sus pedidos (§4.3).
     */
    private static final Set<String> VEN_TODOS = Set.of("ROLE_ALMACEN", "ROLE_ADMINISTRACION", "ROLE_SOPORTE");

    private final ServicioPedidos pedidos;
    private final ServicioConsultaPedidos consulta;

    ControladorPedidos(ServicioPedidos pedidos, ServicioConsultaPedidos consulta) {
        this.pedidos = pedidos;
        this.consulta = consulta;
    }

    /**
     * Responde 201 si el pedido es nuevo y 200 si es un reenvío.
     */
    @PostMapping
    @PreAuthorize("hasRole('COMERCIAL')")
    ResponseEntity<PedidoCompleto> crear(@Valid @RequestBody PeticionPedido peticion, Principal principal,
                                         HttpServletRequest request) {
        ResultadoCreacion resultado = pedidos.crear(peticion, principal.getName());
        PedidoCompleto pedido = resultado.pedido();

        if (!resultado.nuevo()) {
            return ResponseEntity.ok(pedido);
        }
        return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + pedido.id())).body(pedido);
    }

    @GetMapping
    @PreAuthorize(PUEDEN_CONSULTAR)
    Pagina<ResumenPedido> listar(
            @RequestParam(required = false) EstadoPedido estado,
            @RequestParam(required = false) String clienteId,
            @RequestParam(required = false) UUID idOrigen,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant hasta,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "" + Pagina.TAMANO_POR_DEFECTO) @Min(1) @Max(Pagina.TAMANO_MAXIMO) int tamano,
            Authentication usuario) {
        FiltroPedidos filtro = new FiltroPedidos(estado, clienteId, idOrigen, desde, hasta);
        return consulta.listar(filtro, pagina, tamano, usuario.getName(), puedeVerTodos(usuario));
    }

    /**
     * @param codigo el {@code id} que ve quien usa la API ({@code PED-0180}), no el interno
     */
    @GetMapping("/{id}")
    @PreAuthorize(PUEDEN_CONSULTAR)
    PedidoCompleto ver(@PathVariable("id") String codigo, Authentication usuario) {
        return consulta.ver(codigo, usuario.getName(), puedeVerTodos(usuario));
    }

    @GetMapping("/{id}/historial")
    @PreAuthorize(PUEDEN_CONSULTAR)
    List<CambioDeEstado> verHistorial(@PathVariable("id") String codigo, Authentication usuario) {
        return consulta.verHistorial(codigo, usuario.getName(), puedeVerTodos(usuario));
    }

    /**
     * El rol sale del token firmado, nunca de un parámetro que pueda cambiar quien llama.
     */
    private static boolean puedeVerTodos(Authentication usuario) {
        return usuario.getAuthorities().stream().anyMatch(permiso -> VEN_TODOS.contains(permiso.getAuthority()));
    }

}
