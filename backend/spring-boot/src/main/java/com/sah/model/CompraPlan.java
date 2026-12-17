package com.sah.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Plan asignado a una empresa (tabla compras_plan).
 *
 * La empresa elige el plan en el formulario público de contacto y paga
 * por fuera de la plataforma; el administrador de SAH registra aquí el
 * plan y su vigencia (PlanService.asignar). La plataforma no recibe
 * pagos ni datos de tarjetas.
 */
@Entity
@Table(name = "compras_plan")
public class CompraPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    /** Administrador de SAH que registró el plan. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario registradoPor;

    /** Precio del plan en el momento de la asignación. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Column(name = "fecha_compra", nullable = false, updatable = false)
    private LocalDateTime fechaCompra;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    public CompraPlan() {
    }

    @PrePersist
    void antesDeGuardar() {
        if (fechaCompra == null) {
            fechaCompra = LocalDateTime.now();
        }
    }

    /** true mientras no haya pasado la fecha de vigencia. */
    public boolean estaVigente(LocalDate hoy) {
        return !vigenteHasta.isBefore(hoy);
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Empresa getEmpresa() {
        return empresa;
    }

    public void setEmpresa(Empresa empresa) {
        this.empresa = empresa;
    }

    public Plan getPlan() {
        return plan;
    }

    public void setPlan(Plan plan) {
        this.plan = plan;
    }

    public Usuario getRegistradoPor() {
        return registradoPor;
    }

    public void setRegistradoPor(Usuario registradoPor) {
        this.registradoPor = registradoPor;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public LocalDateTime getFechaCompra() {
        return fechaCompra;
    }

    public void setFechaCompra(LocalDateTime fechaCompra) {
        this.fechaCompra = fechaCompra;
    }

    public LocalDate getVigenteHasta() {
        return vigenteHasta;
    }

    public void setVigenteHasta(LocalDate vigenteHasta) {
        this.vigenteHasta = vigenteHasta;
    }
}
