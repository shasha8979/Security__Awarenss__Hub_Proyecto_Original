package com.sah.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Compra de un plan por una empresa (tabla compras_plan).
 *
 * Pago simulado: de la tarjeta solo se guardan la marca y los últimos
 * 4 dígitos. El número completo y el CVV nunca llegan a la base de
 * datos (norma PCI DSS); se validan en memoria y se descartan.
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

    /** Administrador de empresa que hizo la compra. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario comprador;

    @Column(nullable = false, length = 100)
    private String titular;

    @Enumerated(EnumType.STRING)
    @Column(name = "marca_tarjeta", nullable = false)
    private MarcaTarjeta marcaTarjeta;

    @Column(name = "ultimos_digitos", nullable = false, length = 4)
    private String ultimosDigitos;

    /** Precio del plan en el momento de la compra. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Column(name = "fecha_compra", nullable = false, updatable = false)
    private LocalDateTime fechaCompra;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    public enum MarcaTarjeta {
        visa,
        mastercard;

        public String etiqueta() {
            return this == visa ? "Visa" : "Mastercard";
        }
    }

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

    public Usuario getComprador() {
        return comprador;
    }

    public void setComprador(Usuario comprador) {
        this.comprador = comprador;
    }

    public String getTitular() {
        return titular;
    }

    public void setTitular(String titular) {
        this.titular = titular;
    }

    public MarcaTarjeta getMarcaTarjeta() {
        return marcaTarjeta;
    }

    public void setMarcaTarjeta(MarcaTarjeta marcaTarjeta) {
        this.marcaTarjeta = marcaTarjeta;
    }

    public String getUltimosDigitos() {
        return ultimosDigitos;
    }

    public void setUltimosDigitos(String ultimosDigitos) {
        this.ultimosDigitos = ultimosDigitos;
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
