package com.sah.model;

import jakarta.persistence.*;

/** Opción de respuesta de una pregunta (tabla de la migración 001). */
@Entity
@Table(name = "opciones")
public class Opcion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pregunta_id", nullable = false)
    private Pregunta pregunta;

    @Column(nullable = false, length = 255)
    private String texto;

    @Column(name = "es_correcta", nullable = false)
    private Boolean esCorrecta;

    @Column(nullable = false)
    private Integer orden;

    public Opcion() {
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Pregunta getPregunta() { return pregunta; }
    public void setPregunta(Pregunta pregunta) { this.pregunta = pregunta; }
    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }
    public Boolean getEsCorrecta() { return esCorrecta; }
    public void setEsCorrecta(Boolean esCorrecta) { this.esCorrecta = esCorrecta; }
    public Integer getOrden() { return orden; }
    public void setOrden(Integer orden) { this.orden = orden; }
}
