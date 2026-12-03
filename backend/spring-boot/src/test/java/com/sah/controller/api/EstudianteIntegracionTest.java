package com.sah.controller.api;

import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Permisos para crear estudiantes por la API, contra MariaDB:
 * - Solo ADMIN_EMPRESA (POST /api/estudiantes) -> 201.
 * - La empresa sale del usuario autenticado, no del JSON.
 * - ADMIN del sistema y estudiante -> 403, por cualquier ruta.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EstudianteIntegracionTest {

    private static final String DOMINIO = "@est.sah-pruebas.com";
    private static final String CLAVE = "ClaveEst-2026";

    @Autowired private MockMvc mvc;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Empresa miEmpresa;
    private Empresa otraEmpresa;
    private Usuario adminEmpresa;
    private String sufijo;

    private RequestPostProcessor comoAdminEmpresa;
    private static final RequestPostProcessor COMO_ADMIN = user("admin@sah.com").roles("ADMIN");

    @BeforeEach
    void crearDatos() {
        sufijo = Long.toString(System.nanoTime(), 36);
        miEmpresa = empresaRepository.save(empresa("EST-A-" + sufijo));
        otraEmpresa = empresaRepository.save(empresa("EST-B-" + sufijo));

        adminEmpresa = new Usuario();
        adminEmpresa.setNombres("Jefe");
        adminEmpresa.setApellidos("Empresa");
        adminEmpresa.setCorreo("jefe." + sufijo + DOMINIO);
        adminEmpresa.setPassword(passwordEncoder.encode(CLAVE));
        adminEmpresa.setRol("admin_empresa");
        adminEmpresa.setEstado("activo");
        adminEmpresa.setEmpresa(miEmpresa);
        adminEmpresa = usuarioRepository.save(adminEmpresa);

        comoAdminEmpresa = user(adminEmpresa.getCorreo()).roles("ADMIN_EMPRESA");
    }

    @AfterEach
    void borrarDatos() {
        usuarioRepository.findAll().stream()
                .filter(u -> u.getCorreo().endsWith(DOMINIO))
                .forEach(usuarioRepository::delete);
        empresaRepository.delete(miEmpresa);
        empresaRepository.delete(otraEmpresa);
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

    private String json(String correo, String extra) {
        return "{\"nombres\":\"Ana\",\"apellidos\":\"Gómez\",\"correo\":\"" + correo
                + "\",\"password\":\"" + CLAVE + "\"" + extra + "}";
    }

    @Test
    @DisplayName("ADMIN_EMPRESA crea estudiante: 201, rol empleado, su empresa (ignora empresaId y rol del JSON), BCrypt")
    void adminEmpresaCrea() throws Exception {
        String correo = "ana." + sufijo + DOMINIO;

        mvc.perform(post("/api/estudiantes").with(comoAdminEmpresa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(correo, ",\"rol\":\"admin\",\"empresaId\":" + otraEmpresa.getId())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.rol").value("empleado"))
                .andExpect(jsonPath("$.empresaId").value(miEmpresa.getId()))
                .andExpect(jsonPath("$.password").doesNotExist());

        Usuario creado = usuarioRepository.findByCorreo(correo).orElseThrow();
        assertEquals("empleado", creado.getRol());
        assertEquals(miEmpresa.getId(),
                usuarioRepository.findById(creado.getId()).orElseThrow().getEmpresa().getId());
        assertTrue(creado.getPassword().startsWith("$2a$"));
        assertTrue(passwordEncoder.matches(CLAVE, creado.getPassword()));

        // Y lo ve en la lista de estudiantes de su empresa
        mvc.perform(get("/api/estudiantes").with(comoAdminEmpresa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].correo").value(correo));
    }

    @Test
    @DisplayName("ADMIN del sistema -> 403 en /api/estudiantes y en /api/usuarios con rol empleado")
    void adminNoPuede() throws Exception {
        String correo = "colado." + sufijo + DOMINIO;

        mvc.perform(post("/api/estudiantes").with(COMO_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(correo, "")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/usuarios").with(COMO_ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(correo, ",\"rol\":\"empleado\",\"empresaId\":" + miEmpresa.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje")
                        .value("Solo un administrador de empresa puede crear estudiantes."));

        assertTrue(usuarioRepository.findByCorreo(correo).isEmpty());
    }

    @Test
    @DisplayName("Estudiante -> 403; sin credenciales -> 401")
    void otrosNoPueden() throws Exception {
        mvc.perform(post("/api/estudiantes").with(user("x" + DOMINIO).roles("EMPLEADO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("y." + sufijo + DOMINIO, "")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/estudiantes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("y." + sufijo + DOMINIO, "")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Carga CSV de estudiantes: ADMIN_EMPRESA -> 200 en su empresa; ADMIN -> 403")
    void cargaCsv() throws Exception {
        String correo = "csv." + sufijo + DOMINIO;
        MockMultipartFile archivo = new MockMultipartFile("archivo", "estudiantes.csv", "text/csv",
                ("nombres;apellidos;correo\nLeo;Paz;" + correo + "\n").getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/estudiantes/carga-csv").file(archivo).with(COMO_ADMIN))
                .andExpect(status().isForbidden());
        assertTrue(usuarioRepository.findByCorreo(correo).isEmpty());

        mvc.perform(multipart("/api/estudiantes/carga-csv").file(archivo).with(comoAdminEmpresa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(1));

        Usuario creado = usuarioRepository.findByCorreo(correo).orElseThrow();
        assertEquals("empleado", creado.getRol());
        assertEquals(miEmpresa.getId(),
                usuarioRepository.findById(creado.getId()).orElseThrow().getEmpresa().getId());
        assertTrue(creado.getPassword().startsWith("$2a$"));
    }

    @Test
    @DisplayName("Datos no válidos -> 400 con el campo")
    void datosInvalidos() throws Exception {
        mvc.perform(post("/api/estudiantes").with(comoAdminEmpresa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombres\":\"\",\"apellidos\":\"G\",\"correo\":\"mal\",\"password\":\"corta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.correo").exists())
                .andExpect(jsonPath("$.campos.password").exists());
    }
}
