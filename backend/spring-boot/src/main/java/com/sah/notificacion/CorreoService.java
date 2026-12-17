package com.sah.notificacion;

import com.sah.dto.SolicitudContactoDTO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

/**
 * Envio de correos de la plataforma (Sesion 8).
 *
 * - La configuracion SMTP (servidor, usuario, clave) llega por variables
 *   de entorno; nunca se escribe en el codigo.
 * - Con MAIL_ENABLED=false (valor por defecto en desarrollo) no se envia
 *   nada: solo se registra en el log que el correo se omitio.
 * - Un fallo del servidor de correo no detiene la operacion principal
 *   (registro o asignacion): se registra y se devuelve false.
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);

    private final JavaMailSender mailSender;
    private final boolean habilitado;
    private final String remitente;

    public CorreoService(
            JavaMailSender mailSender,
            @Value("${sah.correo.habilitado:false}") boolean habilitado,
            @Value("${sah.correo.remitente:no-reply@sah.local}") String remitente) {

        this.mailSender = mailSender;
        this.habilitado = habilitado;
        this.remitente = remitente;
    }

    /** Correo de bienvenida con la contraseña temporal del usuario. */
    public boolean enviarBienvenida(String correo, String nombres, String claveTemporal) {

        String texto = "Hola " + nombres + ",\n\n"
                + "Se creó tu cuenta en Security Awareness Hub.\n\n"
                + "Usuario: " + correo + "\n"
                + "Contraseña temporal: " + claveTemporal + "\n\n"
                + "Por seguridad, no compartas esta contraseña con nadie.\n"
                + "Si no esperabas este mensaje, comunícate con el administrador.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        return enviar(correo, "Bienvenido a Security Awareness Hub", texto);
    }

    /** Aviso al estudiante de que tiene un curso o evaluación nuevo. */
    public boolean enviarAvisoAsignacion(
            String correo, String nombres, String tipo, String titulo) {

        String texto = "Hola " + nombres + ",\n\n"
                + "Se te asignó " + tipo + ": \"" + titulo + "\".\n\n"
                + "Ingresa a Security Awareness Hub, sección \"Mis capacitaciones\", "
                + "para comenzar.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        return enviar(correo, "Nueva capacitación asignada: " + titulo, texto);
    }

    /** Aviso a la empresa de que SAH activó su plan. */
    public boolean enviarAvisoPlanAsignado(PlanAsignadoEvento asignado) {

        DateTimeFormatter fecha = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        String texto = "Hola,\n\n"
                + "Ya activamos el plan " + asignado.plan() + " para " + asignado.empresa() + ".\n\n"
                + "Estudiantes: " + (asignado.maxEstudiantes() == null ? "sin límite" : "hasta " + asignado.maxEstudiantes()) + "\n"
                + "Vigente hasta: " + asignado.vigenteHasta().format(fecha) + "\n\n"
                + "El administrador de tu empresa ya puede ingresar a Security Awareness Hub "
                + "para registrar a los estudiantes y asignarles las capacitaciones.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        return enviar(asignado.correoEmpresa(),
                "Tu plan " + asignado.plan() + " está activo — Security Awareness Hub", texto);
    }

    /**
     * Solicitud del formulario público de contacto, dirigida al equipo de SAH.
     * Responder-a (Reply-To) es el correo de la empresa: al pulsar "Responder"
     * en el buzón, la respuesta le llega directamente a quien escribió.
     */
    public boolean enviarSolicitudContacto(String destinatario, SolicitudContactoDTO s) {

        String texto = "Nueva solicitud de contacto desde el sitio web de Security Awareness Hub.\n\n"
                + "EMPRESA\n"
                + "Nombre: " + s.empresa() + "\n"
                + "NIT: " + opcional(s.nit()) + "\n"
                + "Plan de interés: " + s.plan() + "\n\n"
                + "CONTACTO\n"
                + "Nombre: " + s.nombreContacto() + "\n"
                + "Cargo: " + opcional(s.cargo()) + "\n"
                + "Correo: " + s.correo() + "\n"
                + "Teléfono: " + s.telefono() + "\n\n"
                + "MENSAJE\n"
                + (s.mensaje() == null || s.mensaje().isBlank() ? "(sin mensaje)" : s.mensaje()) + "\n\n"
                + "La persona autorizó el tratamiento de sus datos para ser contactada.\n"
                + "Responde a este correo para escribirle directamente a la empresa.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        return enviar(destinatario,
                "Solicitud de contacto: " + s.empresa() + " — plan " + s.plan(),
                texto, s.correo());
    }

    /** Código para que la empresa confirme su correo antes de enviar la solicitud. */
    public boolean enviarCodigoVerificacionContacto(
            String correo, String nombre, String codigo, long minutosVigencia) {

        String texto = "Hola " + nombre + ",\n\n"
                + "Recibimos tu solicitud de información en Security Awareness Hub.\n"
                + "Para confirmar que este correo es tuyo, escribe este código en la página:\n\n"
                + "    " + codigo + "\n\n"
                + "El código vence en " + minutosVigencia + " minutos. No lo compartas con nadie:\n"
                + "nuestro equipo nunca te lo pedirá por teléfono ni por chat.\n\n"
                + "Si no fuiste tú, ignora este mensaje: la solicitud no se enviará.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        // El código va solo en el cuerpo: el asunto queda escrito en el log
        return enviar(correo, "Tu código de verificación — Security Awareness Hub", texto);
    }

    /**
     * Copia para la empresa de la solicitud que confirmó: le queda constancia
     * en su correo de qué envió y de que el equipo la recibió.
     */
    public boolean enviarConfirmacionSolicitud(SolicitudContactoDTO s) {

        String texto = "Hola " + s.nombreContacto() + ",\n\n"
                + "Confirmamos tu correo y recibimos tu solicitud. Nuestro equipo la revisará\n"
                + "y te contactará pronto a este correo o al teléfono " + s.telefono() + ".\n\n"
                + "RESUMEN DE TU SOLICITUD\n"
                + "Empresa: " + s.empresa() + "\n"
                + "NIT: " + opcional(s.nit()) + "\n"
                + "Plan de interés: " + s.plan() + "\n"
                + "Mensaje: " + (s.mensaje() == null || s.mensaje().isBlank() ? "(sin mensaje)" : s.mensaje()) + "\n\n"
                + "Si algún dato no es correcto, responde a este correo.\n\n"
                + "Security Awareness Hub — Capacita · Concientiza · Protege";

        return enviar(s.correo(), "Recibimos tu solicitud — Security Awareness Hub", texto);
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? "—" : valor;
    }

    boolean enviar(String destinatario, String asunto, String texto) {
        return enviar(destinatario, asunto, texto, null);
    }

    boolean enviar(String destinatario, String asunto, String texto, String responderA) {

        if (!habilitado) {
            log.info("Correo deshabilitado (MAIL_ENABLED=false): no se envió \"{}\" a {}",
                    asunto, destinatario);
            return false;
        }

        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(remitente);
        mensaje.setTo(destinatario);
        mensaje.setSubject(asunto);
        mensaje.setText(texto);
        if (responderA != null && !responderA.isBlank()) {
            mensaje.setReplyTo(responderA);
        }

        try {
            mailSender.send(mensaje);
            log.info("Correo \"{}\" enviado a {}", asunto, destinatario);
            return true;
        } catch (MailException ex) {
            // No se registra el cuerpo: puede contener la contraseña temporal
            log.warn("No se pudo enviar el correo \"{}\" a {}: {}",
                    asunto, destinatario, ex.getMessage());
            return false;
        }
    }
}
