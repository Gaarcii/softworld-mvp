package com.softworld.backend.pedidos;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Generated;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pedido comercial (HU-01). La API lo identifica por {@code codigo}; el {@code id} no sale del backend (ADR-005).
 *
 * <p>El cliente y el usuario son de otros módulos: aquí solo se guarda su id, sin relación JPA (ADR-001).
 */
@Entity
@Table(name = "pedido")
class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * {@code PED-0180}. Lo calcula PostgreSQL al insertar.
     */
    @Generated
    @Column(name = "codigo", insertable = false, updatable = false)
    private String codigo;

    /**
     * Lo genera la PWA una sola vez. Es único en la base de datos: en eso se basa la idempotencia (contrato §9.1).
     */
    @Column(name = "id_origen", nullable = false, updatable = false)
    private UUID idOrigen;

    @Column(name = "cliente_id", nullable = false, updatable = false)
    private Long clienteId;

    @Column(name = "estado", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private EstadoPedido estado = EstadoPedido.PENDIENTE_RESERVA;

    @Column(name = "creado_por", nullable = false, updatable = false)
    private Long creadoPor;

    /**
     * Cuándo lo registró el comercial en la PWA. Opcional e informativa (contrato §5).
     */
    @Column(name = "fecha_creacion_cliente", updatable = false)
    private Instant fechaCreacionCliente;

    /**
     * Cuándo lo guardó el servidor. Es la fecha que cuenta.
     */
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private Instant fechaRegistro;

    @Column(name = "fecha_ultimo_cambio", nullable = false)
    private Instant fechaUltimoCambio;

    /**
     * Solo en pedidos rechazados (contrato §7.7).
     */
    @Column(name = "motivo", length = 200)
    private String motivo;

    /**
     * Bloqueo optimista (contrato §9.2). Lo gestiona Hibernate.
     */
    @Version
    @Column(name = "version", nullable = false)
    private int version;

    /**
     * Se guardan con el pedido, cada una con su reserva.
     */
    @OneToMany(mappedBy = "pedido", cascade = CascadeType.PERSIST)
    @OrderBy("numero")
    private List<LineaPedido> lineas = new ArrayList<>();

    /**
     * Solo para JPA.
     */
    protected Pedido() {
    }

    Pedido(UUID idOrigen, Long clienteId, Long creadoPor, Instant fechaCreacionCliente, Instant fechaRegistro) {
        this.idOrigen = idOrigen;
        this.clienteId = clienteId;
        this.creadoPor = creadoPor;
        this.fechaCreacionCliente = fechaCreacionCliente;
        this.fechaRegistro = fechaRegistro;
        this.fechaUltimoCambio = fechaRegistro;
    }

    /**
     * Añade una línea al final, con el número que le toca y su reserva pendiente.
     */
    void anadirLinea(Long productoId, int cantidad) {
        lineas.add(new LineaPedido(this, lineas.size() + 1, productoId, cantidad));
    }

    Long getId() {
        return id;
    }

    String getCodigo() {
        return codigo;
    }

    UUID getIdOrigen() {
        return idOrigen;
    }

    Long getClienteId() {
        return clienteId;
    }

    EstadoPedido getEstado() {
        return estado;
    }

    Long getCreadoPor() {
        return creadoPor;
    }

    Instant getFechaCreacionCliente() {
        return fechaCreacionCliente;
    }

    Instant getFechaRegistro() {
        return fechaRegistro;
    }

    Instant getFechaUltimoCambio() {
        return fechaUltimoCambio;
    }

    String getMotivo() {
        return motivo;
    }

    int getVersion() {
        return version;
    }

    List<LineaPedido> getLineas() {
        return lineas;
    }

}
