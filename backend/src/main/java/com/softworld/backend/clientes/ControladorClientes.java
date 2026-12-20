package com.softworld.backend.clientes;

import com.softworld.backend.compartido.web.Pagina;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Búsqueda y ficha de cliente (contrato §7.3). El almacén no tiene acceso (§4.3).
 */
@RestController
@RequestMapping("/clientes")
@PreAuthorize("hasAnyRole('COMERCIAL', 'ADMINISTRACION', 'SOPORTE')")
class ControladorClientes {

    private final ServicioClientes clientes;

    ControladorClientes(ServicioClientes clientes) {
        this.clientes = clientes;
    }

    @GetMapping
    Pagina<ResumenCliente> buscar(
            @RequestParam String q,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "" + Pagina.TAMANO_POR_DEFECTO) @Min(1) @Max(Pagina.TAMANO_MAXIMO) int tamano) {
        return clientes.buscar(q, pagina, tamano);
    }

    /**
     * @param codigo el {@code id} que ve quien usa la API ({@code CLI-0007}), no el interno
     */
    @GetMapping("/{id}")
    FichaCliente ver(@PathVariable("id") String codigo) {
        return clientes.ver(codigo);
    }

}
