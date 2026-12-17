package com.sah.service;

import com.sah.dto.SolicitudContactoDTO;
import com.sah.notificacion.CorreoService;
import com.sah.service.ContactoService.Resultado;
import com.sah.service.ContactoService.Verificacion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas del formulario de contacto (código de verificación) sin servidor ni base de datos. */
class ContactoServiceTest {

    /** Reloj que la prueba puede adelantar. */
    private static final class RelojManual extends Clock {
        private Instant ahora = Instant.parse("2026-12-16T15:00:00Z");

        void adelantar(Duration d) { ahora = ahora.plus(d); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zona) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    private CorreoService correo;
    private RelojManual reloj;
    private ContactoService servicio;

    @BeforeEach
    void preparar() {
        correo = mock(CorreoService.class);
        when(correo.enviarCodigoVerificacionContacto(anyString(), anyString(), anyString(), anyLong()))
                .thenReturn(true);
        when(correo.enviarSolicitudContacto(anyString(), any())).thenReturn(true);
        reloj = new RelojManual();
        servicio = new ContactoService(correo, "contacto@sah.test", 3, reloj);
    }

    private static SolicitudContactoDTO solicitud(String empresa, String sitioWeb) {
        return new SolicitudContactoDTO(empresa, null, "Marta Ríos", null, "marta@lallave.test",
                "3001234567", "Básico", "  Hola  ", true, sitioWeb);
    }

    /** Código que el servicio mandó en el último correo de verificación. */
    private String ultimoCodigo(int veces) {
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(correo, times(veces)).enviarCodigoVerificacionContacto(
                eq("marta@lallave.test"), eq("Marta Ríos"), codigo.capture(), eq(15L));
        return codigo.getValue();
    }

    @Test
    @DisplayName("Flujo completo: el código llega a la empresa y al confirmarlo la solicitud llega a SAH")
    void flujoCompleto() {
        ContactoService.Inicio inicio = servicio.solicitarCodigo(
                solicitud("La Llave\r\nBcc: victima@x.test", null), "1.1.1.1");

        assertEquals(Resultado.CODIGO_ENVIADO, inicio.resultado());
        String codigo = ultimoCodigo(1);
        assertTrue(codigo.matches("\\d{6}"));
        verify(correo, never()).enviarSolicitudContacto(anyString(), any());

        assertEquals(Resultado.ENVIADA, servicio.confirmar(inicio.verificacion(), " " + codigo + " "));

        ArgumentCaptor<SolicitudContactoDTO> enviada = ArgumentCaptor.forClass(SolicitudContactoDTO.class);
        verify(correo).enviarSolicitudContacto(eq("contacto@sah.test"), enviada.capture());
        assertEquals("La Llave Bcc: victima@x.test", enviada.getValue().empresa());
        assertEquals("Hola", enviada.getValue().mensaje());
        // La empresa recibe la copia de su solicitud
        verify(correo).enviarConfirmacionSolicitud(enviada.getValue());

        // El mismo código no sirve dos veces
        assertEquals(Resultado.SIN_INTENTOS, servicio.confirmar(inicio.verificacion(), codigo));
        verify(correo, times(1)).enviarSolicitudContacto(anyString(), any());
    }

    @Test
    @DisplayName("Código incorrecto: descuenta intentos y al quinto error se bloquea")
    void codigoIncorrecto() {
        Verificacion v = servicio.solicitarCodigo(solicitud("A", null), "1.1.1.1").verificacion();
        String codigo = ultimoCodigo(1);
        String malo = codigo.equals("000000") ? "111111" : "000000";

        for (int restantes = 4; restantes >= 1; restantes--) {
            assertEquals(Resultado.CODIGO_INCORRECTO, servicio.confirmar(v, malo));
            assertEquals(restantes, v.intentosRestantes());
        }
        assertEquals(Resultado.SIN_INTENTOS, servicio.confirmar(v, malo));
        // Ni siquiera el código correcto sirve después de agotar los intentos
        assertEquals(Resultado.SIN_INTENTOS, servicio.confirmar(v, codigo));
        verify(correo, never()).enviarSolicitudContacto(anyString(), any());
    }

    @Test
    @DisplayName("Código vencido a los 15 minutos; al reenviar, el anterior deja de servir")
    void vencidoYReenvio() {
        Verificacion v = servicio.solicitarCodigo(solicitud("A", null), "1.1.1.1").verificacion();
        String primero = ultimoCodigo(1);

        reloj.adelantar(Duration.ofMinutes(16));
        assertEquals(Resultado.CODIGO_VENCIDO, servicio.confirmar(v, primero));

        assertEquals(Resultado.CODIGO_ENVIADO, servicio.reenviarCodigo(v, "1.1.1.1"));
        String segundo = ultimoCodigo(2);
        if (!segundo.equals(primero)) {
            assertEquals(Resultado.CODIGO_INCORRECTO, servicio.confirmar(v, primero));
        }
        assertEquals(Resultado.ENVIADA, servicio.confirmar(v, segundo));
    }

    @Test
    @DisplayName("Campo trampa lleno: ROBOT y no sale ningún correo")
    void robot() {
        ContactoService.Inicio inicio = servicio.solicitarCodigo(solicitud("Spam", "http://spam.test"), "1.1.1.1");

        assertEquals(Resultado.ROBOT, inicio.resultado());
        assertNull(inicio.verificacion());
        verify(correo, never()).enviarCodigoVerificacionContacto(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    @DisplayName("Límite por IP de códigos enviados; se libera tras una hora y no afecta a otras IP")
    void limitePorIp() {
        for (int i = 0; i < 3; i++) {
            assertEquals(Resultado.CODIGO_ENVIADO, servicio.solicitarCodigo(solicitud("A", null), "2.2.2.2").resultado());
        }
        assertEquals(Resultado.LIMITE_SUPERADO, servicio.solicitarCodigo(solicitud("A", null), "2.2.2.2").resultado());
        assertEquals(Resultado.CODIGO_ENVIADO, servicio.solicitarCodigo(solicitud("B", null), "3.3.3.3").resultado());

        reloj.adelantar(Duration.ofMinutes(61));
        assertEquals(Resultado.CODIGO_ENVIADO, servicio.solicitarCodigo(solicitud("A", null), "2.2.2.2").resultado());
    }

    @Test
    @DisplayName("Un correo que no sale no gasta los intentos de la IP")
    void fallidoNoCuenta() {
        when(correo.enviarCodigoVerificacionContacto(anyString(), anyString(), anyString(), anyLong()))
                .thenReturn(false, false, false, false, true);

        for (int i = 0; i < 4; i++) {
            ContactoService.Inicio inicio = servicio.solicitarCodigo(solicitud("A", null), "5.5.5.5");
            assertEquals(Resultado.ERROR_CORREO, inicio.resultado());
            assertNull(inicio.verificacion());
        }
        assertNotNull(servicio.solicitarCodigo(solicitud("A", null), "5.5.5.5").verificacion());
    }

    @Test
    @DisplayName("Sin destinatario configurado: ERROR_CORREO y no se pide código")
    void sinDestinatario() {
        ContactoService sinDestino = new ContactoService(correo, "", 3, reloj);

        assertEquals(Resultado.ERROR_CORREO, sinDestino.solicitarCodigo(solicitud("A", null), "4.4.4.4").resultado());
        verify(correo, never()).enviarCodigoVerificacionContacto(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    @DisplayName("El correo se muestra oculto en la página de verificación")
    void correoOculto() {
        Verificacion v = servicio.solicitarCodigo(solicitud("A", null), "6.6.6.6").verificacion();
        assertEquals("ma***@lallave.test", v.correoOculto());
    }
}
