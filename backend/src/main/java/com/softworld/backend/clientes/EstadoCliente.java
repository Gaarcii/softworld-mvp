package com.softworld.backend.clientes;

/**
 * Solo se pueden hacer pedidos a clientes activos (contrato §5). Se guarda con este mismo nombre en {@code cliente}.
 */
enum EstadoCliente {

    ACTIVO, INACTIVO

}
