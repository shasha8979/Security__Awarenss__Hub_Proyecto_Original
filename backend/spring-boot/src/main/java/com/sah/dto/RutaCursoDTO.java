package com.sah.dto;

import java.util.List;

/**
 * Ruta de aprendizaje de una asignación, vista por el estudiante:
 * módulos y lecciones con su estado, progreso y evaluación final.
 *
 * @param siguienteLeccionId primera lección sin terminar (null si no queda ninguna)
 * @param evaluacion         evaluación final (null si la ruta no tiene)
 */
public record RutaCursoDTO(
        Integer asignacionId,
        String tipo,
        String titulo,
        String descripcion,
        Integer duracionHoras,
        String estadoAsignacion,
        List<ModuloDTO> modulos,
        int totalLecciones,
        int leccionesCompletadas,
        Integer siguienteLeccionId,
        EvaluacionDTO evaluacion
) {

    /** true si la asignación no tiene lecciones ni evaluación: se avanza a mano. */
    public boolean sinContenido() {
        return totalLecciones == 0 && evaluacion == null;
    }

    public boolean completada() {
        return "completado".equals(estadoAsignacion);
    }

    /**
     * Avance de 0 a 100. Cada lección cuenta un paso y la evaluación
     * aprobada otro, para que el 100 % solo llegue al aprobarla.
     */
    public int porcentaje() {
        if (completada()) {
            return 100;
        }
        int pasos = totalLecciones + (evaluacion == null ? 0 : 1);
        return pasos == 0 ? 0 : leccionesCompletadas * 100 / pasos;
    }

    /** @param estado completado, actual o bloqueado */
    public record ModuloDTO(
            Integer id,
            int orden,
            String titulo,
            String descripcion,
            String estado,
            int completadas,
            List<LeccionDTO> lecciones
    ) {
    }

    /** @param estado completada, disponible o bloqueada */
    public record LeccionDTO(
            Integer id,
            int orden,
            String titulo,
            int minutos,
            String estado
    ) {
    }

    /**
     * @param disponible   true cuando ya se terminaron todas las lecciones
     * @param mejorPuntaje mejor nota obtenida (null si no hay intentos)
     */
    public record EvaluacionDTO(
            Integer id,
            String titulo,
            String descripcion,
            int porcentajeAprobacion,
            int numeroPreguntas,
            boolean disponible,
            boolean aprobada,
            Integer mejorPuntaje,
            int intentos
    ) {
    }
}
