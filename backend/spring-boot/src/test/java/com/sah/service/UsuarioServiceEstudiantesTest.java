package com.sah.service;

import com.sah.exception.AccesoDenegadoException;
import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.notificacion.CuentaCreadaEvento;
import com.sah.notificacion.UsuarioRegistradoEvento;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reglas de UsuarioService para crear estudiantes (sin base de datos):
 * solo el administrador de empresa, en su propia empresa, con BCrypt.
 */
class UsuarioServiceEstudiantesTest {

    private UsuarioRepository usuarioRepository;
    private EmpresaRepository empresaRepository;
    private final PasswordEncoder cifrador = new BCryptPasswordEncoder();
    private UsuarioService servicio;
    private ApplicationEventPublisher eventos;

    private Empresa miEmpresa;

    @BeforeEach
    void preparar() {
        usuarioRepository = mock(UsuarioRepository.class);
        empresaRepository = mock(EmpresaRepository.class);
        eventos = mock(ApplicationEventPublisher.class);
        servicio = new UsuarioService(usuarioRepository, empresaRepository,
                cifrador, mock(EntityManager.class), eventos);

        miEmpresa = new Empresa();
        miEmpresa.setId(7);
        miEmpresa.setNombre("Mi empresa");
        miEmpresa.setEstado(Empresa.EstadoEmpresa.activo);
        when(empresaRepository.findById(7)).thenReturn(Optional.of(miEmpresa));
        when(usuarioRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Usuario usuario(String correo, String rol, Empresa empresa) {
        Usuario u = new Usuario();
        u.setId(correo.hashCode());
        u.setNombres("N");
        u.setApellidos("A");
        u.setCorreo(correo);
        u.setRol(rol);
        u.setEstado("activo");
        u.setEmpresa(empresa);
        when(usuarioRepository.findByCorreo(correo)).thenReturn(Optional.of(u));
        when(usuarioRepository.findById(u.getId())).thenReturn(Optional.of(u));
        return u;
    }

    private static Usuario datos(String correo) {
        Usuario d = new Usuario();
        d.setNombres("Ana");
        d.setApellidos("Gómez");
        d.setCorreo(correo);
        // Aunque llegue otro rol, el servicio lo ignora
        d.setRol("admin");
        return d;
    }

    @Test
    @DisplayName("Admin de empresa: crea estudiante con rol empleado, SU empresa y BCrypt")
    void adminEmpresaCrea() {
        usuario("jefe@a.com", "admin_empresa", miEmpresa);

        servicio.registrarEstudiante(datos("ana@a.com"), "ClaveSegura1", "jefe@a.com");

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(guardado.capture());
        assertEquals("empleado", guardado.getValue().getRol());
        assertEquals("activo", guardado.getValue().getEstado());
        assertEquals(7, guardado.getValue().getEmpresa().getId());
        assertTrue(guardado.getValue().getPassword().startsWith("$2a$"));
        assertTrue(cifrador.matches("ClaveSegura1", guardado.getValue().getPassword()));

        // Aviso de cuenta creada: rol y empresa en texto, sin la contraseña
        ArgumentCaptor<CuentaCreadaEvento> aviso = ArgumentCaptor.forClass(CuentaCreadaEvento.class);
        verify(eventos).publishEvent(aviso.capture());
        assertEquals("ana@a.com", aviso.getValue().correo());
        assertEquals("Estudiante", aviso.getValue().rol());
        assertEquals("Mi empresa", aviso.getValue().empresa());
        assertFalse(aviso.getValue().toString().contains("ClaveSegura1"));
    }

    @Test
    @DisplayName("Sin contraseña: genera una temporal, la envía por correo y obliga a cambiarla")
    void sinContrasenaGeneraTemporal() {
        usuario("jefe@a.com", "admin_empresa", miEmpresa);

        UsuarioService.CuentaNueva cuenta =
                servicio.crearEstudiante(datos("ana@a.com"), null, "jefe@a.com");

        String temporal = cuenta.claveTemporal();
        assertEquals(ClaveTemporal.LONGITUD, temporal.length());
        assertTrue(cuenta.usuario().isDebeCambiarClave());
        assertTrue(cifrador.matches(temporal, cuenta.usuario().getPassword()));

        // Correo de bienvenida con la clave temporal (el mismo de la carga CSV)
        ArgumentCaptor<UsuarioRegistradoEvento> bienvenida =
                ArgumentCaptor.forClass(UsuarioRegistradoEvento.class);
        verify(eventos).publishEvent(bienvenida.capture());
        assertEquals("ana@a.com", bienvenida.getValue().correo());
        assertEquals(temporal, bienvenida.getValue().claveTemporal());
    }

    @Test
    @DisplayName("Con contraseña escrita: no hay temporal ni cambio obligatorio")
    void conContrasenaNoObligaACambiar() {
        usuario("jefe@a.com", "admin_empresa", miEmpresa);

        UsuarioService.CuentaNueva cuenta =
                servicio.crearEstudiante(datos("ana@a.com"), "ClaveSegura1", "jefe@a.com");

        assertFalse(cuenta.tieneClaveTemporal());
        assertFalse(cuenta.usuario().isDebeCambiarClave());
    }

    @Test
    @DisplayName("Primer ingreso: crea su contraseña personal (8-72, coinciden, distinta de la temporal)")
    void cambiarMiClave() {
        Usuario ana = usuario("ana@a.com", "empleado", miEmpresa);
        ana.setPassword(cifrador.encode("Temporal1234"));
        ana.setDebeCambiarClave(true);

        assertThrows(IllegalArgumentException.class,
                () -> servicio.cambiarMiClave("ana@a.com", "corta", "corta"));
        IllegalArgumentException distintas = assertThrows(IllegalArgumentException.class,
                () -> servicio.cambiarMiClave("ana@a.com", "MiClave-2026", "MiClave-2027"));
        assertEquals("Las contraseñas no coinciden.", distintas.getMessage());
        IllegalArgumentException igual = assertThrows(IllegalArgumentException.class,
                () -> servicio.cambiarMiClave("ana@a.com", "Temporal1234", "Temporal1234"));
        assertEquals("La nueva contraseña debe ser distinta de la temporal.", igual.getMessage());
        assertTrue(ana.isDebeCambiarClave());

        servicio.cambiarMiClave("ana@a.com", "MiClave-2026", "MiClave-2026");

        assertFalse(ana.isDebeCambiarClave());
        assertTrue(cifrador.matches("MiClave-2026", ana.getPassword()));
        assertFalse(cifrador.matches("Temporal1234", ana.getPassword()));
    }

    @Test
    @DisplayName("El admin crea un administrador de empresa: también se avisa por correo")
    void avisoAlCrearAdministradorDeEmpresa() {
        Usuario jefe = datos("nuevo.jefe@a.com");
        jefe.setRol("admin_empresa");
        jefe.setEstado("activo");

        servicio.registrarUsuario(jefe, "ClaveSegura1", 7);

        ArgumentCaptor<CuentaCreadaEvento> aviso = ArgumentCaptor.forClass(CuentaCreadaEvento.class);
        verify(eventos).publishEvent(aviso.capture());
        assertEquals("Administrador de empresa", aviso.getValue().rol());
        assertEquals("Mi empresa", aviso.getValue().empresa());
    }

    @Test
    @DisplayName("Administrador del sistema o estudiante -> AccesoDenegadoException (403)")
    void otrosRolesNoCrean() {
        usuario("admin@a.com", "admin", null);
        usuario("est@a.com", "empleado", miEmpresa);

        assertThrows(AccesoDenegadoException.class,
                () -> servicio.registrarEstudiante(datos("x@a.com"), "ClaveSegura1", "admin@a.com"));
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.registrarEstudiante(datos("x@a.com"), "ClaveSegura1", "est@a.com"));
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.registrarEstudiante(datos("x@a.com"), "ClaveSegura1", "nadie@a.com"));
        verify(usuarioRepository, never()).saveAndFlush(any());
        // Si no se crea la cuenta, no sale ningún aviso
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Admin de empresa sin empresa asignada -> 403")
    void adminEmpresaSinEmpresa() {
        usuario("jefe@a.com", "admin_empresa", null);

        assertThrows(AccesoDenegadoException.class,
                () -> servicio.registrarEstudiante(datos("x@a.com"), "ClaveSegura1", "jefe@a.com"));
    }

    @Test
    @DisplayName("registrarUsuario con rol empleado y cambiar un usuario a estudiante -> 403")
    void caminoGeneralBloqueado() {
        Usuario estudiante = datos("x@a.com");
        estudiante.setRol("empleado");
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.registrarUsuario(estudiante, "ClaveSegura1", 7));

        Usuario jefe = usuario("jefe@a.com", "admin_empresa", miEmpresa);
        Usuario cambio = datos("jefe@a.com");
        cambio.setRol("empleado");
        cambio.setEstado("activo");
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.actualizarUsuario(jefe.getId(), cambio, null, 7));

        verify(usuarioRepository, never()).save(any());
        verify(usuarioRepository, never()).saveAndFlush(any());
    }
}
