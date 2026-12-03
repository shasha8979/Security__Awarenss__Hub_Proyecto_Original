package com.sah.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Nota de una evaluación completada: entero de 0 a 100. */
public record CalificacionRequestDTO(

        @NotNull(message = "La calificación es obligatoria")
        @Min(value = 0, message = "La calificación debe estar entre 0 y 100")
        @Max(value = 100, message = "La calificación debe estar entre 0 y 100")
        Integer calificacion
) {
}
