package com.softworld.backend.compartido.registro;

/**
 * Aviso de que se ha respondido una petición a la API. Lo escucha el módulo {@code operacion} para las métricas, y así
 * los demás módulos no dependen de él (ADR-001).
 *
 * @param operacion método y ruta sin el prefijo ni los códigos: {@code GET /pedidos/{id}}
 */
public record PeticionAtendida(String operacion, int estadoHttp, long duracionMs) {
}
