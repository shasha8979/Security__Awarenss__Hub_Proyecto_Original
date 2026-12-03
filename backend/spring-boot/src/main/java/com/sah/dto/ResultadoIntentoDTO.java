package com.sah.dto;

import java.time.LocalDateTime;

/**
 * Un intento de evaluación (tabla intentos_evaluacion) con los nombres
 * del estudiante, su empresa, la evaluación y el curso.
 *
 * @param numeroIntento 1 para el primer intento del estudiante en esa evaluación
 * @param mejorIntento  true en el intento de mayor puntaje del estudiante en
 *                      esa evaluación (si empatan, el primero)
 */
public record ResultadoIntentoDTO(
        Integer id,
        LocalDateTime fecha,
        Integer usuarioId,
        String estudiante,
        String correo,
        Integer empresaId,
        String empresa,
        Integer evaluacionId,
        String evaluacion,
        String curso,
        int numeroIntento,
        int correctas,
        int total,
        int puntaje,
        boolean aprobado,
        boolean mejorIntento
) {
}
