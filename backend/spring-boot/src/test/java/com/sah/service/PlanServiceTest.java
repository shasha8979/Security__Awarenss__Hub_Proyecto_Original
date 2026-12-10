package com.sah.service;

import com.sah.dto.PagoTarjetaDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.PagoInvalidoException;
import com.sah.model.CompraPlan;
import com.sah.model.Empresa;
import com.sah.model.Plan;
import com.sah.model.Usuario;
import com.sah.notificacion.PlanAdquiridoEvento;
import com.sah.repository.CompraPlanRepository;
import com.sah.repository.PlanRepository;
import com.sah.repository.UsuarioRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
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

/** Reglas de la compra de planes (sin base de datos). */
class PlanServiceTest {

    private static final String ANIO_FUTURO = String.valueOf(Year.now().getValue() + 2);

    private PlanRepository planRepository;
    private CompraPlanRepository compraPlanRepository;
    private UsuarioRepository usuarioRepository;
    private ApplicationEventPublisher eventos;
    private PlanService servicio;

    private Empresa empresa;
    private Plan basico;

    @BeforeEach
    void preparar() {
        planRepository = mock(PlanRepository.class);
        compraPlanRepository = mock(CompraPlanRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        eventos = mock(ApplicationEventPublisher.class);
        servicio = new PlanService(planRepository, compraPlanRepository, usuarioRepository, eventos);

        empresa = new Empresa();
        empresa.setId(7);
        empresa.setNombre("Empresa Demo S.A.S.");
        empresa.setNit("900123456-7");
        empresa.setEstado(Empresa.EstadoEmpresa.activo);

        basico = new Plan();
        basico.setId(1);
        basico.setNombre("Básico");
        basico.setMaxEstudiantes(25);
        basico.setDuracionMeses(12);
        basico.setPrecio(new BigDecimal("1200000.00"));
        basico.setEstado(Plan.EstadoPlan.activo);
        when(planRepository.findById(1)).thenReturn(Optional.of(basico));

        when(compraPlanRepository.save(any(CompraPlan.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Usuario usuario(String correo, String rol) {
        Usuario u = new Usuario();
        u.setId(correo.hashCode());
        u.setNombres("Paula");
        u.setApellidos("Rodríguez");
        u.setCorreo(correo);
        u.setRol(rol);
        u.setEstado("activo");
        u.setEmpresa(empresa);
        when(usuarioRepository.findByCorreo(correo)).thenReturn(Optional.of(u));
        return u;
    }

    private static PagoTarjetaDTO visa() {
        return new PagoTarjetaDTO("Paula Rodríguez", "4111 1111 1111 1111", "12", ANIO_FUTURO, "123");
    }

    @Test
    @DisplayName("Compra válida: guarda solo marca y últimos 4, precio del plan, vigencia y avisa a SAH")
    void compraValida() {
        usuario("jefe@demo.com", "admin_empresa");

        CompraPlan compra = servicio.comprar("jefe@demo.com", 1, visa());

        ArgumentCaptor<CompraPlan> guardada = ArgumentCaptor.forClass(CompraPlan.class);
        verify(compraPlanRepository).save(guardada.capture());
        assertEquals(CompraPlan.MarcaTarjeta.visa, guardada.getValue().getMarcaTarjeta());
        assertEquals("1111", guardada.getValue().getUltimosDigitos());
        assertEquals(new BigDecimal("1200000.00"), guardada.getValue().getValor());
        assertEquals(7, guardada.getValue().getEmpresa().getId());
        assertEquals(LocalDate.now().plusMonths(12), compra.getVigenteHasta());

        ArgumentCaptor<PlanAdquiridoEvento> aviso = ArgumentCaptor.forClass(PlanAdquiridoEvento.class);
        verify(eventos).publishEvent(aviso.capture());
        assertEquals("Básico", aviso.getValue().plan());
        assertEquals("Empresa Demo S.A.S.", aviso.getValue().empresa());
        assertEquals("1111", aviso.getValue().ultimosDigitos());
        // El número completo no viaja en el evento del correo
        assertFalse(aviso.getValue().toString().contains("4111111111111111"));
    }

    @Test
    @DisplayName("Tarjeta no válida: no se guarda nada ni se envía correo")
    void tarjetaInvalida() {
        usuario("jefe@demo.com", "admin_empresa");
        PagoTarjetaDTO mala = new PagoTarjetaDTO("Paula", "4111111111111112", "12", ANIO_FUTURO, "123");

        PagoInvalidoException ex = assertThrows(PagoInvalidoException.class,
                () -> servicio.comprar("jefe@demo.com", 1, mala));

        assertTrue(ex.getErrores().containsKey("numero"));
        verify(compraPlanRepository, never()).save(any());
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Solo el administrador de empresa compra (admin del sistema y estudiante -> 403)")
    void soloAdminEmpresa() {
        usuario("admin@sah.com", "admin");
        usuario("ana@demo.com", "empleado");

        assertThrows(AccesoDenegadoException.class,
                () -> servicio.comprar("admin@sah.com", 1, visa()));
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.comprar("ana@demo.com", 1, visa()));
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.comprar("nadie@demo.com", 1, visa()));
        verify(compraPlanRepository, never()).save(any());
    }

    @Test
    @DisplayName("El plan no alcanza si la empresa ya tiene más estudiantes activos que su cupo")
    void cupoInsuficiente() {
        usuario("jefe@demo.com", "admin_empresa");
        when(usuarioRepository.countByEmpresa_IdAndRolAndEstado(7, "empleado", "activo")).thenReturn(30L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> servicio.comprar("jefe@demo.com", 1, visa()));

        assertTrue(ex.getMessage().contains("30 estudiantes activos"));
        verify(compraPlanRepository, never()).save(any());
    }

    @Test
    @DisplayName("Un plan inactivo o inexistente no se puede comprar")
    void planNoDisponible() {
        usuario("jefe@demo.com", "admin_empresa");
        basico.setEstado(Plan.EstadoPlan.inactivo);

        assertThrows(IllegalArgumentException.class,
                () -> servicio.comprar("jefe@demo.com", 1, visa()));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.comprar("jefe@demo.com", 99, visa()));
    }
}
