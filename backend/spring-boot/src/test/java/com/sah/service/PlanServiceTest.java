package com.sah.service;

import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.CompraPlan;
import com.sah.model.Empresa;
import com.sah.model.Plan;
import com.sah.model.Usuario;
import com.sah.notificacion.PlanAsignadoEvento;
import com.sah.repository.CompraPlanRepository;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.PlanRepository;
import com.sah.repository.UsuarioRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de la asignación de planes por el administrador de SAH (sin base de datos). */
class PlanServiceTest {

    private static final String ADMIN = "admin@sah.com";

    private PlanRepository planRepository;
    private CompraPlanRepository compraPlanRepository;
    private UsuarioRepository usuarioRepository;
    private EmpresaRepository empresaRepository;
    private ApplicationEventPublisher eventos;
    private PlanService servicio;

    private Empresa empresa;
    private Plan basico;

    @BeforeEach
    void preparar() {
        planRepository = mock(PlanRepository.class);
        compraPlanRepository = mock(CompraPlanRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        empresaRepository = mock(EmpresaRepository.class);
        eventos = mock(ApplicationEventPublisher.class);
        servicio = new PlanService(planRepository, compraPlanRepository, usuarioRepository,
                empresaRepository, eventos);

        empresa = new Empresa();
        empresa.setId(7);
        empresa.setNombre("Empresa Demo S.A.S.");
        empresa.setNit("900123456-7");
        empresa.setCorreo("contacto@empresademo.test");
        empresa.setEstado(Empresa.EstadoEmpresa.activo);
        when(empresaRepository.findById(7)).thenReturn(Optional.of(empresa));

        basico = new Plan();
        basico.setId(1);
        basico.setNombre("Básico");
        basico.setMaxEstudiantes(25);
        basico.setDuracionMeses(12);
        basico.setPrecio(new BigDecimal("1200000.00"));
        basico.setEstado(Plan.EstadoPlan.activo);
        when(planRepository.findById(1)).thenReturn(Optional.of(basico));

        when(compraPlanRepository.save(any(CompraPlan.class))).thenAnswer(i -> i.getArgument(0));
        registrar(ADMIN, "admin", "activo");
    }

    private Usuario registrar(String correo, String rol, String estado) {
        Usuario u = new Usuario();
        u.setId(correo.hashCode());
        u.setNombres("Nombre");
        u.setApellidos("Apellido");
        u.setCorreo(correo);
        u.setRol(rol);
        u.setEstado(estado);
        when(usuarioRepository.findByCorreo(correo)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    @DisplayName("Asignación válida: precio y vigencia del plan, quién la registró, y aviso a la empresa")
    void asignacionValida() {
        CompraPlan asignado = servicio.asignar(ADMIN, 7, 1);

        assertEquals(empresa, asignado.getEmpresa());
        assertEquals(basico, asignado.getPlan());
        assertEquals(ADMIN, asignado.getRegistradoPor().getCorreo());
        assertEquals(new BigDecimal("1200000.00"), asignado.getValor());
        assertEquals(LocalDate.now().plusMonths(12), asignado.getVigenteHasta());

        ArgumentCaptor<PlanAsignadoEvento> evento = ArgumentCaptor.forClass(PlanAsignadoEvento.class);
        verify(eventos).publishEvent(evento.capture());
        assertEquals("contacto@empresademo.test", evento.getValue().correoEmpresa());
        assertEquals("Básico", evento.getValue().plan());
        assertEquals(25, evento.getValue().maxEstudiantes());
    }

    @Test
    @DisplayName("Solo asigna el administrador de SAH activo (admin de empresa, estudiante o admin inactivo -> 403)")
    void soloAdministradorDeSah() {
        registrar("paula@empresademo.test", "admin_empresa", "activo");
        registrar("laura@empresademo.test", "empleado", "activo");
        registrar("viejo@sah.com", "admin", "inactivo");

        assertThrows(AccesoDenegadoException.class, () -> servicio.asignar("paula@empresademo.test", 7, 1));
        assertThrows(AccesoDenegadoException.class, () -> servicio.asignar("laura@empresademo.test", 7, 1));
        assertThrows(AccesoDenegadoException.class, () -> servicio.asignar("viejo@sah.com", 7, 1));
        assertThrows(AccesoDenegadoException.class, () -> servicio.asignar("nadie@sah.com", 7, 1));

        verify(compraPlanRepository, never()).save(any());
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Empresa inexistente o inactiva: no se asigna")
    void empresaNoValida() {
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.asignar(ADMIN, 99, 1));

        empresa.setEstado(Empresa.EstadoEmpresa.inactivo);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> servicio.asignar(ADMIN, 7, 1));
        assertTrue(ex.getMessage().contains("inactiva"));

        verify(compraPlanRepository, never()).save(any());
    }

    @Test
    @DisplayName("El plan no alcanza si la empresa ya tiene más estudiantes activos que su cupo")
    void cupoInsuficiente() {
        when(usuarioRepository.countByEmpresa_IdAndRolAndEstado(7, "empleado", "activo")).thenReturn(26L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> servicio.asignar(ADMIN, 7, 1));
        assertTrue(ex.getMessage().contains("26 estudiantes activos"));
        verify(compraPlanRepository, never()).save(any());
    }

    @Test
    @DisplayName("Sin plan elegido, o con un plan inactivo o inexistente, no se asigna")
    void planNoDisponible() {
        assertThrows(IllegalArgumentException.class, () -> servicio.asignar(ADMIN, 7, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.asignar(ADMIN, 7, 99));

        basico.setEstado(Plan.EstadoPlan.inactivo);
        assertThrows(IllegalArgumentException.class, () -> servicio.asignar(ADMIN, 7, 1));

        verify(compraPlanRepository, never()).save(any());
    }

    @Test
    @DisplayName("Plan vigente: el último asignado si no ha vencido; vencido -> sin plan vigente")
    void planVigente() {
        CompraPlan vencido = new CompraPlan();
        vencido.setPlan(basico);
        vencido.setVigenteHasta(LocalDate.now().minusDays(1));
        when(compraPlanRepository.findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(7))
                .thenReturn(Optional.of(vencido));

        assertTrue(servicio.planVigente(7).isEmpty());
        assertTrue(servicio.ultimoPlan(7).isPresent());

        vencido.setVigenteHasta(LocalDate.now());
        assertTrue(servicio.planVigente(7).isPresent());

        assertTrue(servicio.planVigente(null).isEmpty());
    }
}
