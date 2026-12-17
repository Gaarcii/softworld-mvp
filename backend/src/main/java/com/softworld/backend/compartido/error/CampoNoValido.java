package com.softworld.backend.compartido.error;

/** Elemento de {@code errores[]} en {@code DATOS_NO_VALIDOS} (contrato §8): qué campo está mal y por qué. */
public record CampoNoValido(String campo, String mensaje) {
}
