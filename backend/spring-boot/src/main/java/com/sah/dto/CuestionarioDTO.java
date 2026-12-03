package com.sah.dto;

import java.util.List;

/**
 * Evaluación lista para responder. No incluye qué opción es la
 * correcta: esa información nunca llega al navegador.
 */
public record CuestionarioDTO(
        Integer asignacionId,
        Integer evaluacionId,
        String titulo,
        String descripcion,
        int porcentajeAprobacion,
        int intentosPrevios,
        List<PreguntaDTO> preguntas
) {

    public record PreguntaDTO(Integer id, int orden, String enunciado, List<OpcionDTO> opciones) {
    }

    public record OpcionDTO(Integer id, String texto) {
    }
}
