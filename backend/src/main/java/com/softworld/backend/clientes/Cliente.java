package com.softworld.backend.clientes;

import org.hibernate.annotations.Generated;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Cliente con su identificador común (REQ-01). La API lo identifica por {@code codigo}; el {@code id} no sale del backend
 * (ADR-005). En el MVP es de solo lectura: los clientes los carga el script de datos.
 */
@Entity
@Table(name = "cliente")
class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * {@code CLI-0007}. Lo calcula PostgreSQL al insertar.
     */
    @Generated
    @Column(name = "codigo", insertable = false, updatable = false)
    private String codigo;

    /**
     * No es único: dos empresas pueden llamarse igual.
     */
    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    /**
     * Opcional. Solo sale en la ficha y nunca en los logs (contrato §10).
     */
    @Column(name = "telefono", length = 20)
    private String telefono;

    /**
     * Opcional. Solo sale en la ficha y nunca en los logs (contrato §10).
     */
    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "estado", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private EstadoCliente estado = EstadoCliente.ACTIVO;

    /**
     * Solo para JPA.
     */
    protected Cliente() {
    }

    Long getId() {
        return id;
    }

    String getCodigo() {
        return codigo;
    }

    String getNombre() {
        return nombre;
    }

    String getTelefono() {
        return telefono;
    }

    String getEmail() {
        return email;
    }

    EstadoCliente getEstado() {
        return estado;
    }

}
