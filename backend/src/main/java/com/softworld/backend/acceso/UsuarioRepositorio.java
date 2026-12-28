package com.softworld.backend.acceso;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Solo lo usa el módulo acceso: los demás pasan por su servicio (ADR-001). */
interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {

	Optional<Usuario> findByNombreUsuario(String nombreUsuario);

	Optional<Usuario> findByCodigo(String codigo);

}
