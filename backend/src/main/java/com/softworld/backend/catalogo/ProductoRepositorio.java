package com.softworld.backend.catalogo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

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

    /**
     * Todos de una vez, sin paginar. En cualquier estado y sin un orden concreto.
     */
    List<Producto> findByCodigoIn(List<String> codigos);

    /**
     * Comprueba y retiene en la misma sentencia: así, dos pedidos simultáneos no pueden pasarse del stock (ADR-005,
     * decisión 2).
     *
     * @return filas cambiadas: 1 si se ha retenido y 0 si no había suficiente
     */
    @Modifying
    @Query("""
            UPDATE Producto p SET p.stockRetenido = p.stockRetenido + :cantidad
            WHERE p.id = :id AND p.stockFisico - p.stockRetenido >= :cantidad
            """)
    int retener(Long id, int cantidad);

    /**
     * Se consulta aparte porque {@link #retener} cambia la fila sin pasar por la entidad: un {@code Producto} ya cargado
     * seguiría con el valor antiguo.
     */
    @Query("SELECT p.stockFisico - p.stockRetenido FROM Producto p WHERE p.id = :id")
    int consultarDisponible(Long id);

}
