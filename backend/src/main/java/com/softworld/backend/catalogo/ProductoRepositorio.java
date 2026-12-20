package com.softworld.backend.catalogo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Solo lo usa el módulo catálogo: los demás pasan por su servicio (ADR-001).
 */
interface ProductoRepositorio extends JpaRepository<Producto, Long> {

    /**
     * Parte de la descripción, sin distinguir mayúsculas, o código exacto. El estado se repite porque cada lado del
     * {@code Or} necesita el suyo: si no, por código saldrían también los inactivos.
     */
    Page<Producto> findByEstadoAndDescripcionContainingIgnoreCaseOrEstadoAndCodigo(
            EstadoProducto estadoDescripcion, String descripcion,
            EstadoProducto estadoCodigo, String codigo,
            Pageable paginacion);

    /**
     * En cualquier estado. Los códigos que no existen se omiten.
     */
    Page<Producto> findByCodigoIn(List<String> codigos, Pageable paginacion);

}
