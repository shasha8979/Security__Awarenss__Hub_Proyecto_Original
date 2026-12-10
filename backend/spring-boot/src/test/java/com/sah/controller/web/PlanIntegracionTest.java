package com.sah.controller.web;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sah.model.CompraPlan;
import com.sah.model.Empresa;
import com.sah.model.Plan;
import com.sah.model.Usuario;
import com.sah.repository.CompraPlanRepository;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.PlanRepository;
import com.sah.repository.UsuarioRepository;

import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Year;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Compra de un plan de extremo a extremo: página -> seguridad -> servicio
 * -> MariaDB -> commit -> correo a SAH (GreenMail en el puerto 3025).
 *
 * Crea una empresa y su administrador con el dominio planes.sah-pruebas.com
 * y los borra al terminar, junto con sus compras.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sah.correo.habilitado=true",
        "sah.correo.ventas=ventas@sah.test",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=3025",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false"
})
class PlanIntegracionTest {

    private static final String DOMINIO = "@planes.sah-pruebas.com";
    private static final String NUMERO = "4111111111111111";
    private static final String ANIO = String.valueOf(Year.now().getValue() + 2);

    @RegisterExtension
    static GreenMailExtension servidorSmtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired private MockMvc mvc;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private CompraPlanRepository compraPlanRepository;
    @Autowired private JdbcTemplate jdbc;

    private Empresa empresa;
    private Usuario jefe;
    private Plan plan;
    private RequestPostProcessor comoJefe;

    @BeforeEach
    void crearDatos() {
        String sufijo = Long.toString(System.nanoTime(), 36);

        empresa = new Empresa();
        empresa.setNombre("Empresa prueba planes");
        empresa.setNit("PLAN-" + sufijo);
        empresa.setCorreo("contacto" + DOMINIO);
        empresa.setTipo(Empresa.TipoEmpresa.privada);
        empresa.setEstado(Empresa.EstadoEmpresa.activo);
        empresa = empresaRepository.save(empresa);

        jefe = new Usuario();
        jefe.setNombres("Julia");
        jefe.setApellidos("Compras");
        jefe.setCorreo("jefe." + sufijo + DOMINIO);
        jefe.setPassword("{noop}no-se-usa-para-iniciar-sesion");
        jefe.setRol("admin_empresa");
        jefe.setEstado("activo");
        jefe.setEmpresa(empresa);
        jefe = usuarioRepository.save(jefe);

        plan = planRepository.findByEstadoOrderByPrecioAsc(Plan.EstadoPlan.activo).get(0);
        comoJefe = user(jefe.getCorreo()).roles("ADMIN_EMPRESA");
    }

    @AfterEach
    void borrarDatos() {
        jdbc.update("DELETE FROM compras_plan WHERE empresa_id = ?", empresa.getId());
        usuarioRepository.delete(jefe);
        empresaRepository.delete(empresa);
    }

    private String ruta() {
        return "/planes/" + plan.getId() + "/pago";
    }

    @Test
    @DisplayName("Paga con Visa: se guarda solo marca y últimos 4 y a SAH le llega el correo")
    void compraCompleta() throws Exception {
        mvc.perform(post(ruta()).with(comoJefe).with(csrf())
                        .param("titular", "Julia Compras")
                        .param("numero", "4111 1111 1111 1111")
                        .param("mesVencimiento", "12")
                        .param("anioVencimiento", ANIO)
                        .param("cvv", "123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/planes"));

        // En MariaDB: la compra existe con la marca y los últimos 4 dígitos
        CompraPlan compra = compraPlanRepository
                .findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresa.getId()).orElseThrow();
        assertEquals(CompraPlan.MarcaTarjeta.visa, compra.getMarcaTarjeta());
        assertEquals("1111", compra.getUltimosDigitos());
        assertEquals(0, plan.getPrecio().compareTo(compra.getValor()));

        // Ninguna columna de la fila guarda el número completo ni el CVV
        Map<String, Object> fila = jdbc.queryForMap(
                "SELECT * FROM compras_plan WHERE id = ?", compra.getId());
        for (Object valor : fila.values()) {
            String texto = String.valueOf(valor);
            assertFalse(texto.contains(NUMERO), "Se guardó el número completo: " + texto);
            assertFalse(texto.equals("123"), "Se guardó el CVV");
        }

        // Correo al equipo de SAH, después del commit
        assertTrue(servidorSmtp.waitForIncomingEmail(10_000, 1));
        MimeMessage aviso = servidorSmtp.getReceivedMessages()[0];
        assertEquals("ventas@sah.test", aviso.getAllRecipients()[0].toString());
        assertTrue(aviso.getSubject().contains("plan " + plan.getNombre()));
        String cuerpo = (String) aviso.getContent();
        assertTrue(cuerpo.contains("Empresa prueba planes"));
        assertTrue(cuerpo.contains("Visa terminada en 1111"));
        assertFalse(cuerpo.contains(NUMERO));
    }

    @Test
    @DisplayName("Tarjeta no válida: vuelve al formulario con el error, sin repetir el número ni guardar nada")
    void tarjetaInvalida() throws Exception {
        mvc.perform(post(ruta()).with(comoJefe).with(csrf())
                        .param("titular", "Julia Compras")
                        .param("numero", "4111111111111112")
                        .param("mesVencimiento", "12")
                        .param("anioVencimiento", ANIO)
                        .param("cvv", "123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("El número de la tarjeta no es válido")))
                .andExpect(content().string(not(containsString("4111111111111112"))));

        assertTrue(compraPlanRepository
                .findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresa.getId()).isEmpty());
        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }

    @Test
    @DisplayName("Solo el administrador de empresa entra a Planes; sin token CSRF no se registra el pago")
    void permisos() throws Exception {
        mvc.perform(get("/planes").with(comoJefe))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(plan.getNombre())));

        mvc.perform(get("/planes").with(user("admin@sah.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/planes").with(user("ana" + DOMINIO).roles("EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/planes"))
                .andExpect(status().is3xxRedirection());

        // Sin token CSRF el pago no se procesa (la configuración de main
        // redirige en lugar de responder 403): no queda ninguna compra
        mvc.perform(post(ruta()).with(comoJefe)
                        .param("titular", "Julia Compras").param("numero", NUMERO)
                        .param("mesVencimiento", "12").param("anioVencimiento", ANIO).param("cvv", "123"))
                .andExpect(status().is3xxRedirection());

        List<Map<String, Object>> compras = jdbc.queryForList(
                "SELECT id FROM compras_plan WHERE empresa_id = ?", empresa.getId());
        assertTrue(compras.isEmpty());
        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }
}
