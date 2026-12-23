package com.softworld.backend.catalogo;

import com.softworld.backend.compartido.error.CodigoError;
import com.softworld.backend.compartido.error.ErrorDeNegocio;
import com.softworld.backend.compartido.web.Pagina;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Consulta de productos con su disponibilidad (contrato §7.4). Es orientativa: la que cuenta es la que se comprueba al
 * crear el pedido.
 *
 * <p>En los dos métodos, {@code verStock} indica si se incluyen el stock físico y el retenido, además del disponible.
 */
@Service
class ServicioProductos {

    private static final int MINIMO_CARACTERES = 2;
    private static final int MAXIMO_CODIGOS = 100;

    /**
     * El código desempata: sin él, dos productos con la misma descripción podrían repetirse o faltar entre páginas.
     */
    private static final Sort ORDEN = Sort.by("descripcion", "codigo");

    private final ProductoRepositorio productos;

    ServicioProductos(ProductoRepositorio productos) {
        this.productos = productos;
    }

    /**
     * Busca productos activos por parte de la descripción o por código exacto.
     */
    Pagina<ProductoConDisponibilidad> buscar(String q, int pagina, int tamano, boolean verStock) {
        String texto = q.strip();

        if (texto.length() < MINIMO_CARACTERES) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO, "Escribe al menos 2 caracteres para buscar.");
        }

        Pageable paginacion = PageRequest.of(pagina, tamano, ORDEN);
        Page<Producto> encontrados = productos.findByEstadoAndDescripcionContainingIgnoreCaseOrEstadoAndCodigo(
                EstadoProducto.ACTIVO, texto, EstadoProducto.ACTIVO, texto, paginacion);

        return convertir(encontrados, verStock);
    }

    /**
     * Devuelve los productos con esos códigos. Incluye los inactivos, para que la PWA pueda avisar de que un producto
     * del borrador ya no se puede pedir.
     */
    Pagina<ProductoConDisponibilidad> buscarPorCodigos(List<String> codigos, int pagina, int tamano, boolean verStock) {
        if (codigos.isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO, "Indica al menos un código de producto.");
        }
        if (codigos.size() > MAXIMO_CODIGOS) {
            throw new ErrorDeNegocio(CodigoError.PARAMETRO_NO_VALIDO,
                    "Puedes consultar 100 productos como máximo. Quita algunos y vuelve a intentarlo.");
        }

        Pageable paginacion = PageRequest.of(pagina, tamano, ORDEN);
        Page<Producto> encontrados = productos.findByCodigoIn(codigos, paginacion);

        return convertir(encontrados, verStock);
    }

    private static Pagina<ProductoConDisponibilidad> convertir(Page<Producto> encontrados, boolean verStock) {
        return Pagina.de(encontrados, producto -> new ProductoConDisponibilidad(
                producto.getCodigo(),
                producto.getDescripcion(),
                producto.getUnidad(),
                producto.getEstado(),
                producto.getDisponible(),
                verStock ? producto.getStockFisico() : null,
                verStock ? producto.getStockRetenido() : null));
    }

}
