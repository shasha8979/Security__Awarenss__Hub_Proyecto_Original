package com.sah.dto;

/**
 * Curso que se puede asignar, con la evaluación final que le pertenece.
 * La evaluación no se elige aparte: viene con el curso (ruta de aprendizaje).
 *
 * @param evaluacion título de la evaluación final, o null si el curso no tiene
 */
public record CursoAsignableDTO(
        Integer id,
        String titulo,
        String nivel,
        Integer duracionHoras,
        String evaluacion) {
}
