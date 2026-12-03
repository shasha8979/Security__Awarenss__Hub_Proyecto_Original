package com.sah.dto;

/**
 * Indicadores generales de resultados de evaluaciones.
 *
 * @param presentaciones pares (estudiante, evaluación) distintos con al menos un intento
 * @param aprobadas      de esas presentaciones, las aprobadas al menos una vez
 * @param estudiantes    estudiantes distintos que presentaron alguna evaluación
 */
public record ResumenResultadosDTO(
        long intentos,
        long presentaciones,
        long aprobadas,
        long estudiantes,
        int promedioPuntaje
) {

    /** Porcentaje de presentaciones aprobadas (0 si no hay). */
    public int porcentajeAprobadas() {
        return Porcentaje.de(aprobadas, presentaciones);
    }
}
