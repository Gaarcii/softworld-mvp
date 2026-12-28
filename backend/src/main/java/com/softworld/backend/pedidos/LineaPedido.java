package com.softworld.backend.pedidos;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Línea de un pedido: un producto y su cantidad. Nace con su reserva en {@code PENDIENTE} (D-03).
 *
 * <p>El producto es del módulo catálogo: aquí solo se guarda su id, sin relación JPA (ADR-001).
 */
@Entity
@Table(name = "linea_pedido")
class LineaPedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false, updatable = false)
    private Pedido pedido;

    /**
     * 1, 2, 3... dentro del pedido.
     */
    @Column(name = "numero", nullable = false, updatable = false)
    private int numero;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private Long productoId;

    @Column(name = "cantidad", nullable = false, updatable = false)
    private int cantidad;

    @OneToOne(mappedBy = "linea", cascade = CascadeType.PERSIST, optional = false)
    private Reserva reserva;

    /**
     * Solo para JPA.
     */
    protected LineaPedido() {
    }

    LineaPedido(Pedido pedido, int numero, Long productoId, int cantidad) {
        this.pedido = pedido;
        this.numero = numero;
        this.productoId = productoId;
        this.cantidad = cantidad;
        this.reserva = new Reserva(this);
    }

    Long getId() {
        return id;
    }

    int getNumero() {
        return numero;
    }

    Long getProductoId() {
        return productoId;
    }

    int getCantidad() {
        return cantidad;
    }

    Reserva getReserva() {
        return reserva;
    }

}
