package com.sah.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reglas de VaadinSecurityConfig (pantallas /vaadin/** del módulo de
 * evaluaciones, resultados y reportes), contra la base de datos real
 * como las demás pruebas de integración.
 *
 * MockMvc no ejecuta el servlet de Vaadin: aquí solo se prueba quién
 * pasa el filtro de seguridad.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VaadinSeguridadIntegracionTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("Sin sesión, las pantallas Vaadin envían al login")
    void sinSesionVaAlLogin() throws Exception {
        mvc.perform(get("/vaadin/resultados"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("Un estudiante o un administrador de empresa recibe 403")
    void otrosRolesNoEntran() throws Exception {
        mvc.perform(get("/vaadin/resultados").with(user("e@sah.com").roles("EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/vaadin/preguntas/1").with(user("a@sah.com").roles("ADMIN_EMPRESA")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Las reglas de las páginas Thymeleaf no cambian")
    void thymeleafSinCambios() throws Exception {
        mvc.perform(get("/evaluaciones").with(user("e@sah.com").roles("EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/login"))
                .andExpect(status().isOk());
    }
}
