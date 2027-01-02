package com.softworld.backend.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Solo lo usa el módulo pedidos (ADR-001).
 */
interface PedidoRepositorio extends JpaRepository<Pedido, Long>, JpaSpecificationExecutor<Pedido> {

    /**
     * Detecta los reenvíos: si ya hay un pedido con ese {@code idOrigen}, no se crea otro (contrato §9.1).
     */
    Optional<Pedido> findByIdOrigen(UUID idOrigen);

    /**
     * El pedido con sus líneas y reservas, en una sola consulta: con varias, si el almacén decide entre una y otra,
     * saldría el pedido pendiente con las reservas ya confirmadas.
     */
    @Query("""
            SELECT p FROM Pedido p JOIN FETCH p.lineas l JOIN FETCH l.reserva
            WHERE p.codigo = :codigo
            ORDER BY l.numero
            """)
    Optional<Pedido> buscarConLineas(String codigo);

    @Query("""
            SELECT new com.softworld.backend.pedidos.LineasPorPedido(l.pedido.id, count(l))
            FROM LineaPedido l
            WHERE l.pedido.id IN :ids
            GROUP BY l.pedido.id
            """)
    List<LineasPorPedido> contarLineas(List<Long> ids);

    /**
     * Solo salen los estados que tienen algún pedido.
     */
    @Query("SELECT new com.softworld.backend.pedidos.PedidosPorEstado(p.estado, count(p)) FROM Pedido p GROUP BY p.estado")
    List<PedidosPorEstado> contarPorEstado();

    /**
     * Siempre 0 mientras exista el {@code UNIQUE} de {@code id_origen}. Se cuenta sobre los datos, sin darlo por hecho,
     * porque es la comprobación de K2.
     */
    @Query("SELECT count(p) - count(DISTINCT p.idOrigen) FROM Pedido p")
    long contarDuplicados();

    long countByEstadoAndFechaRegistroBefore(EstadoPedido estado, Instant fecha);

}
