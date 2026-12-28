package com.softworld.backend.pedidos;

import com.softworld.backend.acceso.Rol;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Cambio de estado de un pedido (contrato §5). El historial solo crece: no se modifica ni se borra.
 */
@Entity
@Table(name = "transicion")
class Transicion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pedido_id", nullable = false, updatable = false)
    private Long pedidoId;

    /**
     * Nulo en la creación del pedido.
     */
    @Column(name = "estado_anterior", updatable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private EstadoPedido estadoAnterior;

    @Column(name = "estado_nuevo", nullable = false, updatable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private EstadoPedido estadoNuevo;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    /**
     * Rol con el que actuó el usuario.
     */
    @Column(name = "rol", nullable = false, updatable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Rol rol;

    @Column(name = "fecha", nullable = false, updatable = false)
    private Instant fecha;

    @Column(name = "motivo", updatable = false, length = 200)
    private String motivo;

    /**
     * Enlaza la transición con su línea de log (R4-02).
     */
    @Column(name = "correlation_id", nullable = false, updatable = false)
    private UUID correlationId;

    /**
     * Solo para JPA.
     */
    protected Transicion() {
    }

    Transicion(Long pedidoId, EstadoPedido estadoAnterior, EstadoPedido estadoNuevo, Long usuarioId, Rol rol,
               Instant fecha, String motivo, UUID correlationId) {
        this.pedidoId = pedidoId;
        this.estadoAnterior = estadoAnterior;
        this.estadoNuevo = estadoNuevo;
        this.usuarioId = usuarioId;
        this.rol = rol;
        this.fecha = fecha;
        this.motivo = motivo;
        this.correlationId = correlationId;
    }

    Long getId() {
        return id;
    }

    Long getPedidoId() {
        return pedidoId;
    }

    EstadoPedido getEstadoAnterior() {
        return estadoAnterior;
    }

    EstadoPedido getEstadoNuevo() {
        return estadoNuevo;
    }

    Long getUsuarioId() {
        return usuarioId;
    }

    Rol getRol() {
        return rol;
    }

    Instant getFecha() {
        return fecha;
    }

    String getMotivo() {
        return motivo;
    }

    UUID getCorrelationId() {
        return correlationId;
    }

}
