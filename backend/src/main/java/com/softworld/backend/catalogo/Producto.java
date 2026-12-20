package com.softworld.backend.catalogo;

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
 * Producto con su stock (supuesto S-36). La API lo identifica por {@code codigo}; el {@code id} no sale del backend
 * (ADR-005). Los productos los carga el script de datos.
 */
@Entity
@Table(name = "producto")
class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * {@code PRD-0042}. Lo calcula PostgreSQL al insertar.
     */
    @Generated
    @Column(name = "codigo", insertable = false, updatable = false)
    private String codigo;

    @Column(name = "descripcion", nullable = false, length = 200)
    private String descripcion;

    /**
     * Unidad en la que se pide: {@code ud}, {@code caja}...
     */
    @Column(name = "unidad", nullable = false, length = 20)
    private String unidad;

    @Column(name = "estado", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private EstadoProducto estado = EstadoProducto.ACTIVO;

    @Column(name = "stock_fisico", nullable = false)
    private int stockFisico;

    /**
     * Suma de las reservas {@code PENDIENTE} y {@code CONFIRMADA}. No tiene setter: se cambia con un UPDATE atómico
     * (ADR-005, decisión 2).
     */
    @Column(name = "stock_retenido", nullable = false)
    private int stockRetenido;

    /**
     * Solo para JPA.
     */
    protected Producto() {
    }

    Long getId() {
        return id;
    }

    String getCodigo() {
        return codigo;
    }

    String getDescripcion() {
        return descripcion;
    }

    String getUnidad() {
        return unidad;
    }

    EstadoProducto getEstado() {
        return estado;
    }

    int getStockFisico() {
        return stockFisico;
    }

    int getStockRetenido() {
        return stockRetenido;
    }

    /**
     * Lo que se puede pedir ahora. Se calcula y no se guarda (ADR-005).
     */
    int getDisponible() {
        return stockFisico - stockRetenido;
    }

}
