package com.softworld.backend.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Historial de los pedidos. Solo lo usa el módulo pedidos (ADR-001), y solo para añadir y leer: no se modifica ni se borra.
 */
interface TransicionRepositorio extends JpaRepository<Transicion, Long> {

    /**
     * En el orden en que se anotaron.
     */
    List<Transicion> findByPedidoIdOrderById(Long pedidoId);

}
