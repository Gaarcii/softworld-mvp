package com.softworld.backend.pedidos;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Historial de los pedidos. Solo lo usa el módulo pedidos (ADR-001), y solo para añadir y leer: no se modifica ni se borra.
 */
interface TransicionRepositorio extends JpaRepository<Transicion, Long> {

}
