package com.softworld.backend.clientes;

import com.softworld.backend.compartido.web.Pagina;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/clientes")
@PreAuthorize("hasAnyRole('COMERCIAL', 'ADMINISTRACION', 'SOPORTE')")
class ControladorClientes {

    private final ServicioClientes clientes;

    ControladorClientes(ServicioClientes clientes) {
        this.clientes = clientes;
    }

    @GetMapping("/{id}")
    FichaCliente ver(@PathVariable String id) {
        return clientes.ver(id);
    }

    @GetMapping
    Pagina<ResumenCliente> buscar(@RequestParam String q, @RequestParam(defaultValue = "0") @Min(0) int pagina, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamano) {
        return clientes.buscar(q, pagina, tamano);
    }

}
