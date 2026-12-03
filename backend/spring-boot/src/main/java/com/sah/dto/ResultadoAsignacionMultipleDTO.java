package com.sah.dto;

import java.util.List;

/**
 * Resultado de asignar varios cursos a la vez.
 *
 * @param asignados títulos de los cursos asignados
 * @param omitidos  títulos de los cursos que el estudiante ya tenía (no se duplican)
 */
public record ResultadoAsignacionMultipleDTO(List<String> asignados, List<String> omitidos) {
}
