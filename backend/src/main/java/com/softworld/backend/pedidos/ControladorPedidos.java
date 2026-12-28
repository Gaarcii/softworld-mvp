package com.softworld.backend.pedidos;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;

/**
 * Pedidos (HU-01, contrato §7.5). Cada operación declara su rol (§4.3).
 */
@RestController
@RequestMapping("/pedidos")
class ControladorPedidos {

    private final ServicioPedidos pedidos;

    ControladorPedidos(ServicioPedidos pedidos) {
        this.pedidos = pedidos;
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

}
