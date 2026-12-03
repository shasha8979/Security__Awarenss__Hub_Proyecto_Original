package com.sah.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Un envío del cuestionario de una evaluación, con su nota. */
@Entity
@Table(name = "intentos_evaluacion")
public class IntentoEvaluacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "usuario_id", nullable = false)
    private Integer usuarioId;

    @Column(name = "evaluacion_id", nullable = false)
    private Integer evaluacionId;

    @Column(nullable = false)
    private Integer correctas;

    @Column(nullable = false)
    private Integer total;

    /** Porcentaje de respuestas correctas, de 0 a 100. */
    @Column(nullable = false)
    private Integer puntaje;

    @Column(nullable = false)
    private Boolean aprobado;

    @Column(nullable = false)
    private LocalDateTime fecha;

    public IntentoEvaluacion() {
    }

    public IntentoEvaluacion(Integer usuarioId, Integer evaluacionId,
                             int correctas, int total, int puntaje, boolean aprobado) {
        this.usuarioId = usuarioId;
        this.evaluacionId = evaluacionId;
        this.correctas = correctas;
        this.total = total;
        this.puntaje = puntaje;
        this.aprobado = aprobado;
        this.fecha = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public Integer getUsuarioId() { return usuarioId; }
    public Integer getEvaluacionId() { return evaluacionId; }
    public Integer getCorrectas() { return correctas; }
    public Integer getTotal() { return total; }
    public Integer getPuntaje() { return puntaje; }
    public Boolean getAprobado() { return aprobado; }
    public LocalDateTime getFecha() { return fecha; }
}
