package com.softworld.backend.operacion;

/** Respuesta de {@code GET /salud} cuando todo funciona (contrato §7.8). */
record Salud(String estado, String version) {
}
