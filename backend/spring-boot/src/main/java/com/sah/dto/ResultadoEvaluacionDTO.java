package com.sah.dto;

/**
 * Resultados (calificaciones) de una evaluación.
 *
 * @param promedio nota promedio de las calificadas, o null si ninguna
 *                 tiene nota todavía
 */
public record ResultadoEvaluacionDTO(
        Integer evaluacionId,
        String evaluacion,
        String curso,
        int porcentajeAprobacion,
        long asignadas,
        long completadas,
        long calificadas,
        Integer promedio,
        long aprobados,
        long reprobados
) {

    /** Completadas que esperan nota. */
    public long sinCalificar() {
        return completadas - calificadas;
    }

    /** Porcentaje de aprobados entre los calificados (0 si no hay notas). */
    public int porcentajeAprobados() {
        return Porcentaje.de(aprobados, calificadas);
    }
}
