package com.sah.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Registro de que un estudiante terminó una lección. */
@Entity
@Table(name = "lecciones_completadas")
public class LeccionCompletada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "usuario_id", nullable = false)
    private Integer usuarioId;

    @Column(name = "leccion_id", nullable = false)
    private Integer leccionId;

    @Column(nullable = false)
    private LocalDateTime fecha;

    public LeccionCompletada() {
    }

    public LeccionCompletada(Integer usuarioId, Integer leccionId) {
        this.usuarioId = usuarioId;
        this.leccionId = leccionId;
        this.fecha = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public Integer getUsuarioId() { return usuarioId; }
    public Integer getLeccionId() { return leccionId; }
    public LocalDateTime getFecha() { return fecha; }
}
