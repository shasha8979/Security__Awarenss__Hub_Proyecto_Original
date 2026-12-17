package com.sah.service;

import com.sah.dto.SolicitudContactoDTO;
import com.sah.notificacion.CorreoService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.Serial;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Formulario público de contacto, en dos pasos:
 *
 * 1. La empresa llena el formulario y recibe en SU correo un código de
 *    verificación de 6 dígitos (válido 15 minutos).
 * 2. Escribe el código en la página; solo entonces la solicitud llega al
 *    correo del equipo de SAH (MAIL_CONTACTO; si no está definido,
 *    MAIL_VENTAS o MAIL_FROM).
 *
 * Así se comprueba que el correo existe y es de quien escribe, y nadie
 * puede usar el formulario para hacer llegar solicitudes a nombre de otro.
 *
 * La solicitud pendiente se guarda en la sesión del visitante (Verificacion),
 * no en la base de datos. Protecciones de la página pública:
 * - límite de correos de verificación por IP (por defecto 5 por hora);
 * - máximo 5 intentos por código; código generado con SecureRandom y
 *   comparado en tiempo constante;
 * - saltos de línea eliminados en los campos de una sola línea (asunto);
 * - campo trampa (honeypot): los robots se descartan sin enviar nada.
 */
@Service
public class ContactoService {

    private static final Logger log = LoggerFactory.getLogger(ContactoService.class);
    private static final Duration VENTANA = Duration.ofHours(1);
    static final Duration VIGENCIA_CODIGO = Duration.ofMinutes(15);
    static final int MAX_INTENTOS = 5;

    /** Resultado de cada paso, para que la página muestre el mensaje adecuado. */
    public enum Resultado {
        CODIGO_ENVIADO, ENVIADA, ROBOT, LIMITE_SUPERADO, ERROR_CORREO,
        CODIGO_INCORRECTO, CODIGO_VENCIDO, SIN_INTENTOS
    }

    /** Solicitud a la espera de que la empresa confirme su correo (va en la sesión). */
    public static final class Verificacion implements Serializable {
        @Serial private static final long serialVersionUID = 1L;

        private final SolicitudContactoDTO solicitud;
        private String codigo;
        private Instant expira;
        private int intentosRestantes;

        private Verificacion(SolicitudContactoDTO solicitud) {
            this.solicitud = solicitud;
        }

        public SolicitudContactoDTO solicitud() { return solicitud; }
        public int intentosRestantes() { return intentosRestantes; }

        /** Correo con la parte local oculta: ma*****@gmail.com */
        public String correoOculto() {
            String correo = solicitud.correo();
            int arroba = correo.indexOf('@');
            if (arroba <= 2) {
                return "***" + correo.substring(Math.max(arroba, 0));
            }
            return correo.substring(0, 2) + "*".repeat(arroba - 2) + correo.substring(arroba);
        }
    }

    /** Resultado del paso 1: si el código salió, la verificación a guardar en la sesión. */
    public record Inicio(Resultado resultado, Verificacion verificacion) { }

    private final CorreoService correoService;
    private final String destinatario;
    private final int maxPorHora;
    private final Clock reloj;
    private final SecureRandom aleatorio = new SecureRandom();
    private final Map<String, Deque<Instant>> enviosPorIp = new ConcurrentHashMap<>();

    @Autowired
    public ContactoService(
            CorreoService correoService,
            @Value("${sah.correo.contacto:}") String destinatario,
            @Value("${sah.contacto.max-por-hora:5}") int maxPorHora) {
        this(correoService, destinatario, maxPorHora, Clock.systemUTC());
    }

    ContactoService(CorreoService correoService, String destinatario, int maxPorHora, Clock reloj) {
        this.correoService = correoService;
        this.destinatario = destinatario;
        this.maxPorHora = maxPorHora;
        this.reloj = reloj;
    }

    // ---------- Paso 1: enviar el código al correo de la empresa ----------

    public Inicio solicitarCodigo(SolicitudContactoDTO solicitud, String ip) {

        if (solicitud.esRobot()) {
            // La página responde como si todo fuera bien: el robot no aprende nada
            log.info("Solicitud de contacto descartada: campo trampa lleno (IP {})", ip);
            return new Inicio(Resultado.ROBOT, null);
        }
        if (!hayDestinatario(solicitud)) {
            return new Inicio(Resultado.ERROR_CORREO, null);
        }

        Verificacion verificacion = new Verificacion(limpiar(solicitud));
        Resultado resultado = enviarCodigo(verificacion, ip);
        return new Inicio(resultado, resultado == Resultado.CODIGO_ENVIADO ? verificacion : null);
    }

    /** Nuevo código para la misma solicitud (el anterior deja de servir). */
    public Resultado reenviarCodigo(Verificacion verificacion, String ip) {
        return enviarCodigo(verificacion, ip);
    }

    private Resultado enviarCodigo(Verificacion v, String ip) {
        if (!registrarIntento(ip)) {
            log.warn("Contacto: más de {} códigos de verificación en una hora (IP {})", maxPorHora, ip);
            return Resultado.LIMITE_SUPERADO;
        }

        String codigo = String.format("%06d", aleatorio.nextInt(1_000_000));
        boolean enviado = correoService.enviarCodigoVerificacionContacto(
                v.solicitud.correo(), v.solicitud.nombreContacto(), codigo,
                VIGENCIA_CODIGO.toMinutes());
        if (!enviado) {
            // No salió ningún correo (SMTP caído o apagado): el intento no cuenta
            liberarIntento(ip);
            return Resultado.ERROR_CORREO;
        }

        v.codigo = codigo;
        v.expira = reloj.instant().plus(VIGENCIA_CODIGO);
        v.intentosRestantes = MAX_INTENTOS;
        return Resultado.CODIGO_ENVIADO;
    }

    // ---------- Paso 2: confirmar el código y avisar al equipo de SAH ----------

    public Resultado confirmar(Verificacion v, String codigoEscrito) {

        if (v.codigo == null || v.intentosRestantes <= 0) {
            return Resultado.SIN_INTENTOS;
        }
        if (reloj.instant().isAfter(v.expira)) {
            return Resultado.CODIGO_VENCIDO;
        }

        String escrito = codigoEscrito == null ? "" : codigoEscrito.replaceAll("\\s", "");
        boolean coincide = MessageDigest.isEqual(
                escrito.getBytes(StandardCharsets.UTF_8), v.codigo.getBytes(StandardCharsets.UTF_8));
        if (!coincide) {
            v.intentosRestantes--;
            return v.intentosRestantes > 0 ? Resultado.CODIGO_INCORRECTO : Resultado.SIN_INTENTOS;
        }

        if (!hayDestinatario(v.solicitud)) {
            return Resultado.ERROR_CORREO;
        }
        // Si el correo al equipo falla, el código sigue sirviendo para reintentar;
        // si sale, se anula para que la misma solicitud no llegue dos veces
        boolean enviado = correoService.enviarSolicitudContacto(destinatario, v.solicitud);
        if (!enviado) {
            return Resultado.ERROR_CORREO;
        }
        v.codigo = null;
        // Copia para la empresa; si falla, la solicitud ya llegó al equipo igual
        correoService.enviarConfirmacionSolicitud(v.solicitud);
        log.info("Solicitud de contacto verificada y enviada al equipo: {}", v.solicitud.empresa());
        return Resultado.ENVIADA;
    }

    // ---------- Auxiliares ----------

    private boolean hayDestinatario(SolicitudContactoDTO solicitud) {
        if (destinatario == null || destinatario.isBlank()) {
            log.warn("Solicitud de contacto de {}: no hay correo de destino configurado "
                    + "(MAIL_CONTACTO, MAIL_VENTAS o MAIL_FROM).", solicitud.empresa());
            return false;
        }
        return true;
    }

    /** Cuenta el intento si la IP no superó el límite de la última hora. */
    private boolean registrarIntento(String ip) {
        Instant ahora = reloj.instant();
        Deque<Instant> envios = enviosPorIp.computeIfAbsent(clave(ip), k -> new ArrayDeque<>());

        synchronized (envios) {
            while (!envios.isEmpty() && envios.peekFirst().isBefore(ahora.minus(VENTANA))) {
                envios.pollFirst();
            }
            if (envios.size() >= maxPorHora) {
                return false;
            }
            envios.addLast(ahora);
        }
        // Evita que el mapa crezca sin límite con IP que ya no escriben
        if (enviosPorIp.size() > 10_000) {
            enviosPorIp.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty()
                            || e.getValue().peekLast().isBefore(ahora.minus(VENTANA));
                }
            });
        }
        return true;
    }

    private void liberarIntento(String ip) {
        Deque<Instant> envios = enviosPorIp.get(clave(ip));
        if (envios != null) {
            synchronized (envios) {
                envios.pollLast();
            }
        }
    }

    private static String clave(String ip) {
        return ip == null ? "?" : ip;
    }

    /** Recorta espacios y quita saltos de línea de los campos de una sola línea. */
    static SolicitudContactoDTO limpiar(SolicitudContactoDTO s) {
        return new SolicitudContactoDTO(
                unaLinea(s.empresa()),
                unaLinea(s.nit()),
                unaLinea(s.nombreContacto()),
                unaLinea(s.cargo()),
                unaLinea(s.correo()),
                unaLinea(s.telefono()),
                s.plan(),
                s.mensaje() == null ? null : s.mensaje().strip(),
                s.aceptaDatos(),
                null);
    }

    private static String unaLinea(String valor) {
        return valor == null ? null : valor.replaceAll("[\\r\\n\\t]+", " ").strip();
    }
}
