package com.sah.service;

import com.sah.dto.ErrorFilaDTO;
import com.sah.dto.ResultadoCargaDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.notificacion.UsuarioRegistradoEvento;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de la carga masiva de usuarios por CSV (Sesion 8).
 * Repositorios, cifrado y eventos se simulan con Mockito; la validacion
 * usa el Validator real de Bean Validation.
 */
class CargaUsuariosCsvServiceTest {

    private static ValidatorFactory fabricaValidadores;

    private UsuarioRepository usuarioRepository;
    private EmpresaRepository empresaRepository;
    private ApplicationEventPublisher eventos;
    private CargaUsuariosCsvService servicio;

    @BeforeAll
    static void crearValidador() {
        fabricaValidadores = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrarValidador() {
        fabricaValidadores.close();
    }

    @BeforeEach
    void preparar() {
        usuarioRepository = mock(UsuarioRepository.class);
        empresaRepository = mock(EmpresaRepository.class);
        eventos = mock(ApplicationEventPublisher.class);

        PasswordEncoder cifrador = mock(PasswordEncoder.class);
        when(cifrador.encode(anyString())).thenAnswer(i -> "{hash}" + i.getArgument(0));

        Validator validador = fabricaValidadores.getValidator();

        servicio = new CargaUsuariosCsvService(
                usuarioRepository, empresaRepository, cifrador,
                validador, eventos, mock(EntityManager.class));

        when(usuarioRepository.buscarCorreosRegistrados(anyCollection()))
                .thenReturn(Set.of());
        when(empresaRepository.findByNit(anyString())).thenReturn(Optional.empty());
        when(empresaRepository.findByNit("900123456-1"))
                .thenReturn(Optional.of(empresa(Empresa.EstadoEmpresa.activo)));
        when(empresaRepository.findByNit("800999000-2"))
                .thenReturn(Optional.of(empresa(Empresa.EstadoEmpresa.inactivo)));
    }

    private static Empresa empresa(Empresa.EstadoEmpresa estado) {
        Empresa empresa = new Empresa();
        empresa.setId(1);
        empresa.setNombre("Empresa de prueba");
        empresa.setEstado(estado);
        return empresa;
    }

    private static InputStream csv(String texto) {
        return new ByteArrayInputStream(texto.getBytes(StandardCharsets.UTF_8));
    }

    private ResultadoCargaDTO cargar(String texto) throws IOException {
        return servicio.cargar("usuarios.csv", csv(texto));
    }

    @Test
    @DisplayName("Filas válidas: se registran como administradores de empresa activos con clave cifrada")
    @SuppressWarnings("unchecked")
    void cargaValida() throws IOException {
        ResultadoCargaDTO resultado = cargar("""
                nombres;apellidos;correo;nit_empresa;rol
                Ana;Gómez;ana@empresa.com;900123456-1;admin_empresa
                Luis;"Pérez; Ríos";luis@empresa.com;900123456-1;admin_empresa
                """);

        assertEquals(2, resultado.totalFilas());
        assertEquals(2, resultado.creados());
        assertEquals(0, resultado.rechazados());

        ArgumentCaptor<List<Usuario>> guardados = ArgumentCaptor.forClass(List.class);
        verify(usuarioRepository).saveAll(guardados.capture());

        Usuario ana = guardados.getValue().get(0);
        assertEquals("admin_empresa", ana.getRol());
        assertEquals("activo", ana.getEstado());
        assertTrue(ana.getPassword().startsWith("{hash}"));

        Usuario luis = guardados.getValue().get(1);
        assertEquals("Pérez; Ríos", luis.getApellidos());
        assertEquals("admin_empresa", luis.getRol());

        // Un correo de bienvenida por usuario, con la clave sin cifrar
        ArgumentCaptor<UsuarioRegistradoEvento> avisos =
                ArgumentCaptor.forClass(UsuarioRegistradoEvento.class);
        verify(eventos, times(2)).publishEvent(avisos.capture());
        String clave = avisos.getAllValues().get(0).claveTemporal();
        assertEquals(12, clave.length());
        assertEquals("{hash}" + clave, ana.getPassword());
        assertNotEquals(clave, avisos.getAllValues().get(1).claveTemporal());
    }

    @Test
    @DisplayName("Filas con error: se informan con su línea y las válidas se registran")
    void filasConErrores() throws IOException {
        when(usuarioRepository.buscarCorreosRegistrados(anyCollection()))
                .thenReturn(Set.of("existe@empresa.com"));

        ResultadoCargaDTO resultado = cargar("""
                nombres,apellidos,correo,nit_empresa,rol
                Ana,Gómez,ana@empresa.com,900123456-1,admin_empresa
                ,Sin nombre,sinnombre@empresa.com,900123456-1,admin_empresa
                Pedro,Mal,correo-invalido,900123456-1,admin_empresa
                Ana,Repetida,ANA@empresa.com,900123456-1,admin_empresa
                Eva,Existe,existe@empresa.com,900123456-1,admin_empresa

                Raul,Admin,raul@empresa.com,900123456-1,admin
                Sara,Nit,sara@empresa.com,111,admin_empresa
                Tom,Inactiva,tom@empresa.com,800999000-2,admin_empresa
                """);

        assertEquals(8, resultado.totalFilas());
        assertEquals(1, resultado.creados());
        assertEquals(7, resultado.rechazados());

        List<Integer> lineas = resultado.errores().stream().map(ErrorFilaDTO::fila).toList();
        assertEquals(List.of(3, 4, 5, 6, 8, 9, 10), lineas);

        List<String> mensajes = resultado.errores().stream().map(ErrorFilaDTO::mensaje).toList();
        assertEquals("Los nombres son obligatorios", mensajes.get(0));
        assertEquals("El correo no tiene un formato válido", mensajes.get(1));
        assertEquals("El correo está repetido en el archivo.", mensajes.get(2));
        assertEquals("Ya existe un usuario con ese correo.", mensajes.get(3));
        assertEquals("El rol debe ser admin_empresa.", mensajes.get(4));
        assertEquals("No existe una empresa con el NIT 111.", mensajes.get(5));
        assertEquals("La empresa con NIT 800999000-2 está inactiva.", mensajes.get(6));
    }

    @Test
    @DisplayName("250 filas válidas se guardan en 3 bloques (100 + 100 + 50)")
    void guardaPorBloques() throws IOException {
        StringBuilder texto = new StringBuilder("nombres;apellidos;correo;nit_empresa;rol\n");
        for (int i = 1; i <= 250; i++) {
            texto.append("Nombre").append(i).append(";Apellido;usuario")
                    .append(i).append("@empresa.com;900123456-1;admin_empresa\n");
        }

        ResultadoCargaDTO resultado = cargar(texto.toString());

        assertEquals(250, resultado.creados());
        verify(usuarioRepository, times(3)).saveAll(anyList());
        // Una sola consulta de correos existentes y una de empresa (cache)
        verify(usuarioRepository, times(1)).buscarCorreosRegistrados(anyCollection());
        verify(empresaRepository, times(1)).findByNit("900123456-1");
    }

    @Test
    @DisplayName("Archivo no válido: extensión, vacío, sin columnas o demasiadas filas -> 400")
    void archivoInvalido() {
        assertThrows(IllegalArgumentException.class,
                () -> servicio.cargar("usuarios.xlsx", csv("nombres;apellidos")));

        assertThrows(IllegalArgumentException.class, () -> cargar(""));

        IllegalArgumentException sinColumnas = assertThrows(
                IllegalArgumentException.class,
                () -> cargar("nombres;apellidos\nAna;Gómez\n"));
        assertTrue(sinColumnas.getMessage().contains("correo, nit_empresa"));

        assertThrows(IllegalArgumentException.class,
                () -> cargar("nombres;apellidos;correo;nit_empresa\n\n"));

        StringBuilder grande = new StringBuilder("nombres;apellidos;correo;nit_empresa\n");
        for (int i = 0; i <= CargaUsuariosCsvService.MAXIMO_FILAS; i++) {
            grande.append("A;B;c").append(i).append("@x.com;1\n");
        }
        assertThrows(IllegalArgumentException.class, () -> cargar(grande.toString()));

        verify(usuarioRepository, never()).saveAll(anyList());
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Acepta el BOM que agrega Excel al guardar CSV UTF-8")
    void aceptaBom() throws IOException {
        ResultadoCargaDTO resultado = cargar(
                "﻿nombres;apellidos;correo;nit_empresa;rol\nAna;Gómez;ana@empresa.com;900123456-1;admin_empresa\n");

        assertEquals(1, resultado.creados());
    }

    private void adminEmpresaConEmpresa(String correo, String rol) {
        Empresa propia = empresa(Empresa.EstadoEmpresa.activo);
        propia.setNit("900123456-1");
        Usuario admin = new Usuario();
        admin.setCorreo(correo);
        admin.setRol(rol);
        admin.setEstado("activo");
        admin.setEmpresa(propia);
        when(usuarioRepository.findConEmpresaByCorreo(correo)).thenReturn(Optional.of(admin));
    }

    @Test
    @DisplayName("Admin de empresa: carga estudiantes de SU empresa; otra empresa u otro rol se rechazan por fila")
    @SuppressWarnings("unchecked")
    void cargaDeEstudiantes() throws IOException {
        adminEmpresaConEmpresa("jefe@empresa.com", "admin_empresa");

        ResultadoCargaDTO resultado = servicio.cargarEstudiantes("estudiantes.csv", csv("""
                nombres;apellidos;correo;nit_empresa;rol
                Ana;Gómez;ana@empresa.com;;
                Luis;Ruiz;luis@empresa.com;111;
                Eva;Mora;eva@empresa.com;;admin_empresa
                """), "jefe@empresa.com");

        assertEquals(1, resultado.creados());
        assertEquals(List.of(3, 4), resultado.errores().stream().map(ErrorFilaDTO::fila).toList());
        assertEquals("Solo puedes registrar estudiantes de tu empresa (NIT 900123456-1).",
                resultado.errores().get(0).mensaje());
        assertEquals("En esta carga solo se registran estudiantes (rol empleado).",
                resultado.errores().get(1).mensaje());

        ArgumentCaptor<List<Usuario>> guardados = ArgumentCaptor.forClass(List.class);
        verify(usuarioRepository).saveAll(guardados.capture());
        Usuario ana = guardados.getValue().get(0);
        assertEquals("empleado", ana.getRol());
        assertEquals(1, ana.getEmpresa().getId());

        // Basta con nombres;apellidos;correo
        assertEquals(1, servicio.cargarEstudiantes("e.csv",
                csv("nombres;apellidos;correo\nLeo;Paz;leo@empresa.com\n"), "jefe@empresa.com").creados());
    }

    @Test
    @DisplayName("Carga de estudiantes por alguien que no es admin de empresa -> 403")
    void cargaDeEstudiantesSinPermiso() {
        adminEmpresaConEmpresa("admin@sah.com", "admin");

        assertThrows(AccesoDenegadoException.class, () -> servicio.cargarEstudiantes("e.csv",
                csv("nombres;apellidos;correo\nLeo;Paz;leo@empresa.com\n"), "admin@sah.com"));
        assertThrows(AccesoDenegadoException.class, () -> servicio.cargarEstudiantes("e.csv",
                csv("nombres;apellidos;correo\nLeo;Paz;leo@empresa.com\n"), "nadie@sah.com"));
        verify(usuarioRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("Una fila de estudiante (explícita o por defecto) -> 403 y no se guarda nada")
    void estudiantesNoPermitidos() {
        // Rol explícito "empleado" junto a una fila válida
        AccesoDenegadoException explicito = assertThrows(AccesoDenegadoException.class, () -> cargar("""
                nombres;apellidos;correo;nit_empresa;rol
                Luis;Pérez;luis@empresa.com;900123456-1;admin_empresa
                Ana;Gómez;ana@empresa.com;900123456-1;empleado
                """));
        assertTrue(explicito.getMessage().startsWith(UsuarioService.SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES));

        // Sin columna rol: el valor por defecto es estudiante
        assertThrows(AccesoDenegadoException.class,
                () -> cargar("nombres;apellidos;correo;nit_empresa\nAna;Gómez;ana@empresa.com;900123456-1\n"));

        verify(usuarioRepository, never()).saveAll(anyList());
        verify(eventos, never()).publishEvent(any());
    }
}
