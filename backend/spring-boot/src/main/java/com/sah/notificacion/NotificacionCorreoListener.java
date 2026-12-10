package com.sah.notificacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia los correos cuando ocurre algo en los servicios.
 *
 * - AFTER_COMMIT: el correo solo sale si los datos quedaron guardados;
 *   si la transaccion se revierte, no se avisa de algo que no existe.
 * - @Async: el envio ocurre en otro hilo, asi un servidor SMTP lento no
 *   hace esperar al administrador (rendimiento en la carga masiva).
 *
 * Los servicios no conocen esta clase: solo publican el evento.
 */
@Component
public class NotificacionCorreoListener {

    private static final Logger log = LoggerFactory.getLogger(NotificacionCorreoListener.class);

    private final CorreoService correoService;
    private final String correoVentas;

    public NotificacionCorreoListener(
            CorreoService correoService,
            @Value("${sah.correo.ventas:}") String correoVentas) {
        this.correoService = correoService;
        this.correoVentas = correoVentas;
    }

    /** Una empresa compró un plan: se avisa al equipo de SAH (MAIL_VENTAS). */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alAdquirirPlan(PlanAdquiridoEvento evento) {
        if (correoVentas == null || correoVentas.isBlank()) {
            log.warn("Compra del plan {} por {}: no hay correo de ventas configurado "
                    + "(MAIL_VENTAS o MAIL_FROM), no se envió el aviso.",
                    evento.plan(), evento.empresa());
            return;
        }
        correoService.enviarAvisoCompraPlan(correoVentas, evento);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alRegistrarUsuario(UsuarioRegistradoEvento evento) {
        correoService.enviarBienvenida(
                evento.correo(), evento.nombres(), evento.claveTemporal());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCrearAsignacion(AsignacionCreadaEvento evento) {
        correoService.enviarAvisoAsignacion(
                evento.correo(), evento.nombres(), evento.tipo(), evento.titulo());
    }
}
