package com.softworld.backend.clientes;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface ClienteRepositorio extends JpaRepository<Cliente, Long> {

    Optional<Cliente> findByCodigo(String codigo);

    Page<Cliente> findByEstadoAndNombreContainingIgnoreCaseOrEstadoAndCodigo(EstadoCliente estadoNombre, String nombre, EstadoCliente estadoCodigo, String codigo, Pageable pageable);
}
