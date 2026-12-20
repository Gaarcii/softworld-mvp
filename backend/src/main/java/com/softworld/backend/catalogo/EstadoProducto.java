package com.softworld.backend.catalogo;

/**
 * Solo se pueden pedir productos activos (contrato §7.5, regla 7). Se guarda con este mismo nombre en {@code producto}.
 */
enum EstadoProducto {

    ACTIVO, INACTIVO

}
