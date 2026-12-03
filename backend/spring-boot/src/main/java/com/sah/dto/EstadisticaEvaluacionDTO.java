package com.sah.dto;

/**
 * Seguimiento del aprendizaje en una evaluación, calculado con los
 * intentos registrados (intentos_evaluacion). Sin intentos, todo queda en 0.
 *
 * @param estudiantes     estudiantes distintos que la presentaron
 * @param aprobados       estudiantes con al menos un intento aprobado
 * @param promedioPuntaje promedio del puntaje de todos los intentos (0 a 100)
 * @param promedioMejor   promedio del mejor puntaje de cada estudiante
 */
public record EstadisticaEvaluacionDTO(
        Integer evaluacionId,
        String evaluacion,
        String curso,
        String estado,
        int porcentajeAprobacion,
        long preguntas,
        long estudiantes,
        long intentos,
        long aprobados,
        int promedioPuntaje,
        int promedioMejor,
        int puntajeMaximo
) {

    /** Porcentaje de estudiantes que aprobaron (0 si nadie la presentó). */
    public int porcentajeAprobados() {
        return Porcentaje.de(aprobados, estudiantes);
    }

    /** Intentos promedio por estudiante, con un decimal. */
    public double intentosPorEstudiante() {
        return estudiantes == 0 ? 0 : Math.round(intentos * 10.0 / estudiantes) / 10.0;
    }
}
