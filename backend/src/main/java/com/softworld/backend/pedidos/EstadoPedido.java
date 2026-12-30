package com.softworld.backend.pedidos;

/**
 * Estado del pedido en el servidor (contrato §6.1). {@code CONFIRMADO} y {@code RECHAZADO} son finales. No hay que
 * confundirlo con el estado de sincronización, que solo existe en la PWA (D-02).
 */
public enum EstadoPedido {

    PENDIENTE_RESERVA, CONFIRMADO, RECHAZADO

}
