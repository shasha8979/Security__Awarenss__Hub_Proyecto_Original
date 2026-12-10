package com.sah.notificacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Se publica cuando una empresa compra un plan de capacitación.
 * NotificacionCorreoListener avisa al equipo de SAH después del commit.
 *
 * De la tarjeta solo viajan la marca y los últimos 4 dígitos.
 */
public record PlanAdquiridoEvento(
        String empresa,
        String nit,
        String plan,
        BigDecimal valor,
        String comprador,
        String correoComprador,
        String marcaTarjeta,
        String ultimosDigitos,
        LocalDateTime fechaCompra,
        LocalDate vigenteHasta
) {
}
