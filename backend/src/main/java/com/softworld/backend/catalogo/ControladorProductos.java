package com.softworld.backend.catalogo;

import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.Pagina;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Productos y disponibilidad (contrato §7.4). Solo para quien crea pedidos y para el almacén (§4.3).
 */
@RestController
@RequestMapping("/productos")
@PreAuthorize("hasAnyRole('COMERCIAL', 'ALMACEN')")
class ControladorProductos {

    private final ServicioProductos productos;

    ControladorProductos(ServicioProductos productos) {
        this.productos = productos;
    }

    /**
     * Busca por texto ({@code q}) o por códigos ({@code ids}): hay que indicar uno de los dos, y solo uno.
     */
    @GetMapping
    Pagina<ProductoConDisponibilidad> buscar(
            @RequestParam(required = false) String q,
            @RequestParam(name = "ids", required = false) List<String> codigos,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "" + Pagina.TAMANO_POR_DEFECTO) @Min(1) @Max(Pagina.TAMANO_MAXIMO) int tamano,
            Authentication usuario) {

        boolean verStock = esDeAlmacen(usuario);

        if (q != null && codigos == null) {
            return productos.buscar(q, pagina, tamano, verStock);
        }
        if (codigos != null && q == null) {
            return productos.buscarPorCodigos(codigos, pagina, tamano, verStock);
        }
        throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO,
                "Busca por texto o por códigos, pero no por los dos a la vez.");
    }

    /**
     * El rol sale del token firmado, nunca de un parámetro que pueda cambiar quien llama.
     */
    private static boolean esDeAlmacen(Authentication usuario) {
        return usuario.getAuthorities().stream()
                .anyMatch(permiso -> "ROLE_ALMACEN".equals(permiso.getAuthority()));
    }

}
