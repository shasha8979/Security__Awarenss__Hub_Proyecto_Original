package com.sah.notificacion;

import java.time.LocalDate;

/**
 * Se publica cuando el equipo de SAH asigna un plan a una empresa.
 * NotificacionCorreoListener avisa a la empresa después del commit.
 *
 * @param maxEstudiantes null si el plan no tiene límite
 */
public record PlanAsignadoEvento(
        String empresa,
        String correoEmpresa,
        String plan,
        Integer maxEstudiantes,
        LocalDate vigenteHasta
) {
}
