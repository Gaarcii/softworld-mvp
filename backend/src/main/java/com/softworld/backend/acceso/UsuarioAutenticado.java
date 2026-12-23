package com.softworld.backend.acceso;

import java.util.Set;

/**
 * Bloque {@code usuario} del login y respuesta de {@code GET /auth/yo} (contrato §7.2).
 *
 * @param id código público del usuario ({@code USR-003}), no el id interno
 */
record UsuarioAutenticado(String id, String nombre, Set<Rol> roles) {
}
