package com.softworld.backend.pedidos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;

/**
 * Reserva de stock de una línea. Su producto y su cantidad son los de la línea (ADR-005).
 */
@Entity
@Table(name = "reserva")
class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * {@code RES-0301}. Lo calcula PostgreSQL al insertar.
     */
    @Generated
    @Column(name = "codigo", insertable = false, updatable = false)
    private String codigo;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "linea_pedido_id", nullable = false, updatable = false)
    private LineaPedido linea;

    @Column(name = "estado", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private EstadoReserva estado = EstadoReserva.PENDIENTE;

    /**
     * Solo para JPA.
     */
    protected Reserva() {
    }

    Reserva(LineaPedido linea) {
        this.linea = linea;
    }

    Long getId() {
        return id;
    }

    String getCodigo() {
        return codigo;
    }

    EstadoReserva getEstado() {
        return estado;
    }

}
