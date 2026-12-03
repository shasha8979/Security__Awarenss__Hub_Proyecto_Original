package com.sah.dto;

import java.util.List;

/**
 * Una lección abierta por el estudiante, con la navegación de la ruta.
 *
 * @param anteriorId lección anterior en la ruta (null si es la primera)
 * @param siguienteId lección siguiente (null si es la última)
 * @param posicion   número de la lección dentro de toda la ruta (desde 1)
 */
public record LeccionVistaDTO(
        Integer asignacionId,
        String tituloCurso,
        int moduloOrden,
        String moduloTitulo,
        Integer id,
        String titulo,
        int minutos,
        List<BloqueContenido> bloques,
        boolean completada,
        Integer anteriorId,
        Integer siguienteId,
        int posicion,
        int totalLecciones
) {
}
