package com.sah.dto;

import java.util.List;

/**
 * Nota de un intento de evaluación con la revisión de cada pregunta.
 *
 * Si el intento no se aprueba, la revisión dice qué preguntas fallaron
 * pero no cuál era la respuesta correcta: así repetir la evaluación
 * exige volver a estudiar, no copiar la respuesta.
 */
public record ResultadoEvaluacionDTO(
        Integer asignacionId,
        String tituloEvaluacion,
        int correctas,
        int total,
        int puntaje,
        int porcentajeAprobacion,
        boolean aprobado,
        List<RevisionDTO> revision
) {

    /** @param respuestaCorrecta solo se informa si el intento se aprobó */
    public record RevisionDTO(
            int orden,
            String enunciado,
            String respuestaElegida,
            boolean correcta,
            String respuestaCorrecta
    ) {
    }
}
