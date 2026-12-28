package com.softworld.backend.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Solo lo usa el módulo pedidos (ADR-001).
 */
interface PedidoRepositorio extends JpaRepository<Pedido, Long> {

    /**
     * Detecta los reenvíos: si ya hay un pedido con ese {@code idOrigen}, no se crea otro (contrato §9.1).
     */
    Optional<Pedido> findByIdOrigen(UUID idOrigen);

}
