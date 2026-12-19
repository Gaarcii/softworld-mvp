package com.softworld.backend.acceso;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {

	Optional<Usuario> findByNombreUsuario(String nombreUsuario);

	Optional<Usuario> findByCodigo(String codigo);

}
