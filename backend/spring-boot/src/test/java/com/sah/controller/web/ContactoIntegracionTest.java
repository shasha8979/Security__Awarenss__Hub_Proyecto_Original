package com.sah.controller.web;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;

import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Formulario público de contacto de extremo a extremo: página sin sesión
 * -> validación -> código al correo de la empresa -> confirmación ->
 * solicitud al correo del equipo de SAH (GreenMail, puerto 3025).
 *
 * Cada prueba usa una IP distinta para que el límite de envíos por IP
 * (3 por hora en esta prueba) no se mezcle entre pruebas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sah.correo.habilitado=true",
        "sah.correo.contacto=contacto@sah.test",
        "sah.contacto.max-por-hora=3",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=3025",
        // Sin usuario ni clave: no se heredan los de Gmail del .env local
        "spring.mail.username=",
        "spring.mail.password=",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false"
})
class ContactoIntegracionTest {

    private static final AtomicInteger SIGUIENTE_IP = new AtomicInteger(1);
    private static final Pattern SEIS_DIGITOS = Pattern.compile("\\b(\\d{6})\\b");

    @RegisterExtension
    static GreenMailExtension servidorSmtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired private MockMvc mvc;

    private static RequestPostProcessor desdeIp(String ip) {
        return peticion -> {
            peticion.setRemoteAddr(ip);
            return peticion;
        };
    }

    private static String nuevaIp() {
        return "10.99.0." + SIGUIENTE_IP.getAndIncrement();
    }

    /** Solicitud válida completa; cada prueba cambia lo que necesita. */
    private static MockHttpServletRequestBuilder solicitudValida(String ip, MockHttpSession sesion) {
        return post("/contacto").session(sesion).with(csrf()).with(desdeIp(ip))
                .param("empresa", "Ferretería La Llave S.A.S.")
                .param("nit", "900123456-7")
                .param("nombreContacto", "Marta Ríos")
                .param("cargo", "Gerente de TI")
                .param("correo", "marta.rios@lallave.test")
                .param("telefono", "+57 300 123 4567")
                .param("plan", "Profesional")
                .param("mensaje", "Queremos capacitar al equipo en phishing.")
                .param("aceptaDatos", "true");
    }

    /** Correo recibido por un destinatario (el orden de llegada no está garantizado). */
    private static MimeMessage recibidoPor(String destinatario) throws Exception {
        for (MimeMessage m : servidorSmtp.getReceivedMessages()) {
            if (m.getAllRecipients()[0].toString().equals(destinatario)) {
                return m;
            }
        }
        throw new AssertionError("No llegó ningún correo a " + destinatario);
    }

    private static String asunto(MimeMessage m) {
        try {
            return m.getSubject();
        } catch (jakarta.mail.MessagingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Código del último correo de verificación recibido. */
    private static String codigoRecibido(int correosEsperados) throws Exception {
        assertTrue(servidorSmtp.waitForIncomingEmail(5000, correosEsperados));
        MimeMessage[] recibidos = servidorSmtp.getReceivedMessages();
        MimeMessage ultimo = recibidos[recibidos.length - 1];
        assertEquals("marta.rios@lallave.test", ultimo.getAllRecipients()[0].toString());
        Matcher m = SEIS_DIGITOS.matcher(GreenMailUtil.getBody(ultimo));
        assertTrue(m.find(), "El correo de verificación debe traer un código de 6 dígitos");
        return m.group(1);
    }

    @Test
    @DisplayName("La página es pública y muestra fijo el plan elegido en las tarjetas")
    void paginaPublicaConPlan() throws Exception {
        mvc.perform(get("/contacto").param("plan", "Empresarial"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Continuar")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("<strong>Empresarial</strong>")))
                .andExpect(content().string(containsString("name=\"plan\" value=\"Empresarial\"")));

        // Sin plan (o con uno que no existe) manda a elegirlo en la página de planes
        mvc.perform(get("/contacto")).andExpect(redirectedUrl(ContactoWebController.PAGINA_PLANES));
        mvc.perform(get("/contacto").param("plan", "Inventado")).andExpect(redirectedUrl(ContactoWebController.PAGINA_PLANES));

        // Sin una solicitud pendiente, la verificación vuelve al formulario
        mvc.perform(get("/contacto/verificar")).andExpect(redirectedUrl("/contacto"));

        mvc.perform(get("/contacto/enviado"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ya recibimos tu solicitud")));
    }

    @Test
    @DisplayName("Flujo completo: código al correo de la empresa y, al confirmarlo, solicitud a SAH")
    void flujoCompleto() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        String ip = nuevaIp();

        mvc.perform(solicitudValida(ip, sesion))
                .andExpect(redirectedUrl("/contacto/verificar"));

        // Antes de confirmar, al equipo de SAH no le llega nada
        String codigo = codigoRecibido(1);
        assertEquals(1, servidorSmtp.getReceivedMessages().length);

        mvc.perform(get("/contacto/verificar").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ma********@lallave.test")));

        mvc.perform(post("/contacto/verificar").session(sesion).with(csrf()).param("codigo", codigo))
                .andExpect(redirectedUrl("/contacto/enviado"));

        // 3 correos: código a la empresa, solicitud al equipo y copia a la empresa
        assertTrue(servidorSmtp.waitForIncomingEmail(5000, 3));
        MimeMessage alEquipo = recibidoPor("contacto@sah.test");
        assertEquals("contacto@sah.test", alEquipo.getAllRecipients()[0].toString());
        assertEquals("marta.rios@lallave.test", alEquipo.getReplyTo()[0].toString());
        assertTrue(alEquipo.getSubject().contains("Ferretería La Llave S.A.S."));
        assertTrue(GreenMailUtil.getBody(alEquipo).contains("900123456-7"));

        MimeMessage copia = java.util.Arrays.stream(servidorSmtp.getReceivedMessages())
                .filter(m -> asunto(m).startsWith("Recibimos tu solicitud"))
                .findFirst().orElseThrow();
        assertEquals("marta.rios@lallave.test", copia.getAllRecipients()[0].toString());
        assertTrue(GreenMailUtil.getBody(copia).contains("Profesional"));

        // La solicitud ya no está pendiente: no se puede confirmar otra vez
        mvc.perform(get("/contacto/verificar").session(sesion)).andExpect(redirectedUrl("/contacto"));
    }

    @Test
    @DisplayName("Código incorrecto: muestra los intentos restantes y no envía la solicitud")
    void codigoIncorrecto() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(solicitudValida(nuevaIp(), sesion)).andExpect(redirectedUrl("/contacto/verificar"));
        String codigo = codigoRecibido(1);

        mvc.perform(post("/contacto/verificar").session(sesion).with(csrf())
                        .param("codigo", codigo.equals("000000") ? "111111" : "000000"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Te quedan 4 intentos")));

        assertFalse(servidorSmtp.waitForIncomingEmail(1000, 2));
    }

    @Test
    @DisplayName("Reenviar código: llega uno nuevo y ese es el que sirve")
    void reenviar() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        String ip = nuevaIp();
        mvc.perform(solicitudValida(ip, sesion)).andExpect(redirectedUrl("/contacto/verificar"));
        codigoRecibido(1);

        mvc.perform(post("/contacto/reenviar").session(sesion).with(csrf()).with(desdeIp(ip)))
                .andExpect(redirectedUrl("/contacto/verificar"));
        String nuevo = codigoRecibido(2);

        mvc.perform(post("/contacto/verificar").session(sesion).with(csrf()).param("codigo", nuevo))
                .andExpect(redirectedUrl("/contacto/enviado"));
        assertTrue(servidorSmtp.waitForIncomingEmail(5000, 3));
    }

    @Test
    @DisplayName("Datos inválidos: muestra los errores, conserva lo escrito y no envía correo")
    void datosInvalidos() throws Exception {
        mvc.perform(post("/contacto").with(csrf()).with(desdeIp(nuevaIp()))
                        .param("empresa", "Ferretería La Llave")
                        .param("correo", "no-es-un-correo")
                        .param("telefono", "abc")
                        .param("plan", "Plan inventado"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Elige un plan en la página de planes")))
                .andExpect(content().string(containsString("El correo no tiene un formato válido")))
                .andExpect(content().string(containsString("Escribe un teléfono válido")))
                .andExpect(content().string(containsString("Debes autorizar el tratamiento de tus datos")))
                .andExpect(content().string(containsString("value=\"Ferretería La Llave\"")));

        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }

    @Test
    @DisplayName("Robot (campo trampa lleno): parece enviada pero no sale ningún correo")
    void robotDescartado() throws Exception {
        mvc.perform(solicitudValida(nuevaIp(), new MockHttpSession()).param("sitioWeb", "http://spam.test"))
                .andExpect(redirectedUrl("/contacto/enviado"));

        assertFalse(servidorSmtp.waitForIncomingEmail(1000, 1));
    }

    @Test
    @DisplayName("Límite por IP: el cuarto código en una hora se rechaza")
    void limitePorIp() throws Exception {
        String ip = nuevaIp();
        for (int i = 0; i < 3; i++) {
            mvc.perform(solicitudValida(ip, new MockHttpSession()))
                    .andExpect(redirectedUrl("/contacto/verificar"));
        }

        mvc.perform(solicitudValida(ip, new MockHttpSession()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Intenta de nuevo más tarde")));

        assertTrue(servidorSmtp.waitForIncomingEmail(5000, 3));
        assertEquals(3, servidorSmtp.getReceivedMessages().length);
    }

    @Test
    @DisplayName("Sin token CSRF (o vencido) no se procesa y vuelve al formulario con aviso")
    void sinCsrf() throws Exception {
        mvc.perform(post("/contacto").with(desdeIp(nuevaIp()))
                        .param("empresa", "Ataque CSRF")
                        .param("plan", "Básico"))
                .andExpect(redirectedUrl("/contacto?expirado&plan=B%C3%A1sico"));

        mvc.perform(get("/contacto").param("expirado", "").param("plan", "Básico"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("por seguridad venció")));

        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }
}
