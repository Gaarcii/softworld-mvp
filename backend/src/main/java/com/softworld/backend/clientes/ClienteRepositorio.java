package com.softworld.backend.clientes;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Solo lo usa el módulo clientes: los demás pasan por su servicio (ADR-001).
 */
interface ClienteRepositorio extends JpaRepository<Cliente, Long> {

    Optional<Cliente> findByCodigo(String codigo);

    /**
     * Parte del nombre, sin distinguir mayúsculas, o código exacto. El estado se repite porque cada lado del {@code Or}
     * necesita el suyo: si no, por código saldrían también los inactivos.
     */
    Page<Cliente> findByEstadoAndNombreContainingIgnoreCaseOrEstadoAndCodigo(
            EstadoCliente estadoNombre, String nombre,
            EstadoCliente estadoCodigo, String codigo,
            Pageable paginacion);

}
