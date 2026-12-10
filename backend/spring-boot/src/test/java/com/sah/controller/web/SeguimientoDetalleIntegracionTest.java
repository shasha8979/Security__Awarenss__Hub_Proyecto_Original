package com.sah.controller.web;

import com.sah.model.Asignacion;
import com.sah.model.Curso;
import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.repository.AsignacionRepository;
import com.sah.repository.CursoRepository;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Detalle del progreso de un estudiante (Seguimiento -> clic), contra MariaDB.
 * Crea dos empresas, un administrador y un estudiante en cada una, y los
 * borra al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SeguimientoDetalleIntegracionTest {

    private static final String DOMINIO = "@detalle.sah-pruebas.com";

    @Autowired private MockMvc mvc;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CursoRepository cursoRepository;
    @Autowired private AsignacionRepository asignacionRepository;

    private Empresa miEmpresa;
    private Empresa otraEmpresa;
    private Usuario jefe;
    private Usuario miEstudiante;
    private Usuario estudianteAjeno;
    private Asignacion asignacion;
    private Curso curso;
    private RequestPostProcessor comoJefe;

    @BeforeEach
    void crearDatos() {
        String sufijo = Long.toString(System.nanoTime(), 36);
        miEmpresa = empresaRepository.save(empresa("DET-A-" + sufijo));
        otraEmpresa = empresaRepository.save(empresa("DET-B-" + sufijo));

        jefe = usuarioRepository.save(usuario("jefe." + sufijo, "admin_empresa", miEmpresa));
        miEstudiante = usuarioRepository.save(usuario("sofia." + sufijo, "empleado", miEmpresa));
        estudianteAjeno = usuarioRepository.save(usuario("otro." + sufijo, "empleado", otraEmpresa));

        curso = cursoRepository.findAll().get(0);
        asignacion = new Asignacion();
        asignacion.setUsuario(miEstudiante);
        asignacion.setCurso(curso);
        asignacion.setTipo(Asignacion.Tipo.curso);
        asignacion = asignacionRepository.save(asignacion);

        comoJefe = user(jefe.getCorreo()).roles("ADMIN_EMPRESA");
    }

    @AfterEach
    void borrarDatos() {
        asignacionRepository.delete(asignacion);
        usuarioRepository.delete(estudianteAjeno);
        usuarioRepository.delete(miEstudiante);
        usuarioRepository.delete(jefe);
        empresaRepository.delete(otraEmpresa);
        empresaRepository.delete(miEmpresa);
    }

    private static Empresa empresa(String nit) {
        Empresa e = new Empresa();
        e.setNombre("Empresa " + nit);
        e.setNit(nit);
        e.setCorreo("contacto" + DOMINIO);
        e.setTipo(Empresa.TipoEmpresa.privada);
        e.setEstado(Empresa.EstadoEmpresa.activo);
        return e;
    }

    private static Usuario usuario(String nombre, String rol, Empresa empresa) {
        Usuario u = new Usuario();
        u.setNombres("Prueba");
        u.setApellidos(nombre);
        u.setCorreo(nombre + DOMINIO);
        u.setPassword("{noop}no-se-usa-para-iniciar-sesion");
        u.setRol(rol);
        u.setEstado("activo");
        u.setEmpresa(empresa);
        return u;
    }

    @Test
    @DisplayName("El admin de empresa ve el detalle de su estudiante: curso, lecciones y evaluación")
    void verDetalle() throws Exception {
        mvc.perform(get("/seguimiento").with(comoJefe))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "/seguimiento/estudiantes/" + miEstudiante.getId())));

        mvc.perform(get("/seguimiento/estudiantes/" + miEstudiante.getId()).with(comoJefe))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Prueba " + miEstudiante.getApellidos())))
                .andExpect(content().string(containsString(curso.getTitulo())))
                .andExpect(content().string(containsString("LECCIONES VISTAS")));
    }

    @Test
    @DisplayName("Un estudiante de otra empresa no se puede ver cambiando el id en la URL")
    void otraEmpresa() throws Exception {
        mvc.perform(get("/seguimiento/estudiantes/" + estudianteAjeno.getId()).with(comoJefe))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/seguimiento"))
                .andExpect(flash().attribute("error", "Ese estudiante no pertenece a tu empresa."));

        // Tampoco el administrador del sistema ni un estudiante entran a Seguimiento
        mvc.perform(get("/seguimiento/estudiantes/" + miEstudiante.getId())
                        .with(user("admin@sah.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/seguimiento/estudiantes/" + miEstudiante.getId())
                        .with(user(miEstudiante.getCorreo()).roles("EMPLEADO")))
                .andExpect(status().isForbidden());
    }
}
