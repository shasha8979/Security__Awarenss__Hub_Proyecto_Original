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

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Asignación de un plan de extremo a extremo: el administrador de SAH lo
 * asigna en Empresas -> seguridad -> servicio -> MariaDB -> commit ->
 * correo a la empresa (GreenMail en el puerto 3025) -> "Mi plan".
 *
 * Crea una empresa y su administrador con el dominio planes.sah-pruebas.com
 * y los borra al terminar, junto con sus planes. Usa el administrador
 * admin@sah.com de los datos de prueba del script SQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sah.correo.habilitado=true",
        "sah.correo.contacto=equipo@sah.test",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=3025",
        // Sin usuario ni clave: no se heredan los de Gmail del .env local
        "spring.mail.username=",
        "spring.mail.password=",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false"
})
class PlanIntegracionTest {

    private static final String DOMINIO = "@planes.sah-pruebas.com";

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
    private final RequestPostProcessor comoAdmin = user("admin@sah.com").roles("ADMIN");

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
        jefe.setApellidos("Jefe");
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
        return "/empresas/" + empresa.getId() + "/plan";
    }

    @Test
    @DisplayName("El admin de SAH asigna el plan: se guarda, la empresa recibe el correo y lo ve en Mi plan")
    void asignacionCompleta() throws Exception {
        // Antes: la empresa no tiene plan
        mvc.perform(get("/planes").with(comoJefe))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("todavía no tiene un plan activo")))
                .andExpect(content().string(containsString("equipo@sah.test")));

        mvc.perform(post(ruta()).with(comoAdmin).with(csrf()).param("planId", plan.getId().toString()))
                .andExpect(redirectedUrl("/empresas"))
                .andExpect(flash().attribute("mensaje", containsString("Plan " + plan.getNombre() + " asignado")));

        // En MariaDB, registrado por el administrador de SAH
        CompraPlan asignado = compraPlanRepository
                .findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresa.getId()).orElseThrow();
        assertEquals(plan.getId(), asignado.getPlan().getId());
        assertEquals(0, plan.getPrecio().compareTo(asignado.getValor()));
        assertEquals(LocalDate.now().plusMonths(plan.getDuracionMeses()), asignado.getVigenteHasta());
        assertEquals("admin@sah.com", jdbc.queryForObject(
                "SELECT u.correo FROM compras_plan c JOIN usuarios u ON u.id = c.usuario_id WHERE c.id = ?",
                String.class, asignado.getId()));

        // Correo a la empresa, después del commit
        assertTrue(servidorSmtp.waitForIncomingEmail(10_000, 1));
        MimeMessage aviso = servidorSmtp.getReceivedMessages()[0];
        assertEquals("contacto" + DOMINIO, aviso.getAllRecipients()[0].toString());
        assertTrue(aviso.getSubject().contains("Tu plan " + plan.getNombre() + " está activo"));

        // Mi plan: lo ve, sin opciones de compra
        mvc.perform(get("/planes").with(comoJefe))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PLAN ACTIVO")))
                .andExpect(content().string(containsString(plan.getNombre())))
                .andExpect(content().string(not(containsString("/pago"))));

        // Empresas muestra el plan y la opción de renovarlo o cambiarlo
        mvc.perform(get("/empresas").with(comoAdmin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Renovar / cambiar")));
    }

    @Test
    @DisplayName("Empresa inactiva o sin plan elegido: no se asigna y se explica el motivo")
    void asignacionRechazada() throws Exception {
        mvc.perform(post(ruta()).with(comoAdmin).with(csrf()))
                .andExpect(redirectedUrl("/empresas"))
                .andExpect(flash().attribute("error", "Elige el plan que vas a asignar."));

        empresa.setEstado(Empresa.EstadoEmpresa.inactivo);
        empresaRepository.save(empresa);
        mvc.perform(post(ruta()).with(comoAdmin).with(csrf()).param("planId", plan.getId().toString()))
                .andExpect(redirectedUrl("/empresas"))
                .andExpect(flash().attribute("error", containsString("está inactiva")));

        assertTrue(compraPlanRepository
                .findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresa.getId()).isEmpty());
        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }

    @Test
    @DisplayName("Solo el admin de SAH asigna; Mi plan es solo del admin de empresa; ya no hay pago")
    void permisos() throws Exception {
        // El administrador de empresa no puede asignarse un plan
        mvc.perform(post(ruta()).with(comoJefe).with(csrf()).param("planId", plan.getId().toString()))
                .andExpect(status().isForbidden());
        // Sin token CSRF tampoco (la configuración redirige en lugar de responder 403)
        mvc.perform(post(ruta()).with(comoAdmin).param("planId", plan.getId().toString()))
                .andExpect(status().is3xxRedirection());

        assertTrue(compraPlanRepository
                .findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresa.getId()).isEmpty());

        // Mi plan
        mvc.perform(get("/planes").with(comoAdmin)).andExpect(status().isForbidden());
        mvc.perform(get("/planes").with(user("ana" + DOMINIO).roles("EMPLEADO"))).andExpect(status().isForbidden());
        mvc.perform(get("/planes")).andExpect(status().is3xxRedirection());

        // La compra con tarjeta ya no existe
        mvc.perform(get("/planes/" + plan.getId() + "/pago").with(comoJefe)).andExpect(status().isNotFound());

        assertEquals(0, servidorSmtp.getReceivedMessages().length);
    }
}
