package com.sah.service;

import com.sah.dto.DetalleEstudianteDTO;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Asignacion;
import com.sah.model.Curso;
import com.sah.model.Empresa;
import com.sah.model.Evaluacion;
import com.sah.model.IntentoEvaluacion;
import com.sah.model.Leccion;
import com.sah.model.Modulo;
import com.sah.model.Usuario;
import com.sah.repository.AsignacionRepository;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.LeccionCompletadaRepository;
import com.sah.repository.ModuloRepository;
import com.sah.repository.PreguntaRepository;
import com.sah.repository.UsuarioRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Detalle del progreso de un estudiante (sin base de datos). */
class DetalleEstudianteServiceTest {

    private UsuarioRepository usuarioRepository;
    private AsignacionRepository asignacionRepository;
    private ModuloRepository moduloRepository;
    private LeccionCompletadaRepository leccionCompletadaRepository;
    private EvaluacionRepository evaluacionRepository;
    private PreguntaRepository preguntaRepository;
    private IntentoEvaluacionRepository intentoRepository;
    private DetalleEstudianteService servicio;

    private Usuario ana;

    @BeforeEach
    void preparar() {
        usuarioRepository = mock(UsuarioRepository.class);
        asignacionRepository = mock(AsignacionRepository.class);
        moduloRepository = mock(ModuloRepository.class);
        leccionCompletadaRepository = mock(LeccionCompletadaRepository.class);
        evaluacionRepository = mock(EvaluacionRepository.class);
        preguntaRepository = mock(PreguntaRepository.class);
        intentoRepository = mock(IntentoEvaluacionRepository.class);
        servicio = new DetalleEstudianteService(usuarioRepository, asignacionRepository,
                moduloRepository, leccionCompletadaRepository, evaluacionRepository,
                preguntaRepository, intentoRepository);

        Empresa demo = new Empresa();
        demo.setId(1);

        ana = new Usuario();
        ana.setId(10);
        ana.setNombres("Ana");
        ana.setApellidos("Ruiz");
        ana.setCorreo("ana@demo.com");
        ana.setRol("empleado");
        ana.setEstado("activo");
        ana.setEmpresa(demo);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(ana));
    }

    private static Leccion leccion(int id) {
        Leccion l = new Leccion();
        ReflectionTestUtils.setField(l, "id", id);
        return l;
    }

    private static IntentoEvaluacion intento(int puntaje, boolean aprobado, LocalDateTime fecha) {
        IntentoEvaluacion i = new IntentoEvaluacion();
        ReflectionTestUtils.setField(i, "puntaje", puntaje);
        ReflectionTestUtils.setField(i, "aprobado", aprobado);
        ReflectionTestUtils.setField(i, "fecha", fecha);
        return i;
    }

    @Test
    @DisplayName("Un estudiante de otra empresa o inexistente -> 'no pertenece a tu empresa'")
    void otraEmpresa() {
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.detalle(10, 2));
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.detalle(99, 1));
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.detalle(10, null));
    }

    @Test
    @DisplayName("Curso: lecciones vistas de la ruta y notas de su evaluación final")
    void cursoConLeccionesYNotas() {
        Curso curso = new Curso();
        curso.setId(5);
        curso.setTitulo("Phishing");

        Asignacion asignacion = new Asignacion();
        asignacion.setUsuario(ana);
        asignacion.setCurso(curso);
        asignacion.setTipo(Asignacion.Tipo.curso);
        asignacion.setEstado(Asignacion.Estado.progreso);
        asignacion.setFechaAsignacion(LocalDateTime.now().minusDays(3));
        when(asignacionRepository.findByUsuario_Id(10)).thenReturn(List.of(asignacion));

        Modulo modulo = new Modulo();
        modulo.setLecciones(List.of(leccion(1), leccion(2), leccion(3), leccion(4)));
        when(moduloRepository.findByCursoIdOrderByOrdenAsc(5)).thenReturn(List.of(modulo));
        when(leccionCompletadaRepository.idsCompletadas(eq(10), any())).thenReturn(Set.of(1, 2, 3));

        Evaluacion finalCurso = new Evaluacion();
        finalCurso.setId(8);
        finalCurso.setTitulo("Evaluación final: Phishing");
        finalCurso.setPorcentajeAprobacion(70);
        finalCurso.setEstado(Evaluacion.EstadoEvaluacion.activo);
        when(evaluacionRepository.findByCursoIdOrderByIdAsc(5)).thenReturn(List.of(finalCurso));
        when(preguntaRepository.existsByEvaluacionId(anyInt())).thenReturn(true);

        LocalDateTime hoy = LocalDateTime.now();
        // El repositorio los entrega del más reciente al más antiguo
        when(intentoRepository.findByUsuarioIdAndEvaluacionIdOrderByFechaDescIdDesc(10, 8))
                .thenReturn(List.of(intento(60, false, hoy), intento(80, true, hoy.minusDays(1))));

        DetalleEstudianteDTO d = servicio.detalle(10, 1);
        DetalleEstudianteDTO.Capacitacion c = d.capacitaciones().get(0);

        assertEquals("Ana Ruiz", d.nombre());
        assertEquals(4, c.leccionesTotal());
        assertEquals(3, c.leccionesCompletadas());
        assertEquals(75, c.porcentajeLecciones());
        assertEquals(2, c.intentos());
        assertEquals(80, c.mejorPuntaje());
        assertEquals(60, c.ultimoPuntaje());
        assertTrue(c.aprobado(), "Aprobó en un intento anterior");
        assertEquals(70, c.minimo());
        assertEquals(80, d.promedioEvaluaciones());
        assertEquals(1, d.evaluacionesAprobadas());
    }

    @Test
    @DisplayName("Evaluación sin presentar: sin intentos ni nota")
    void evaluacionSinPresentar() {
        Evaluacion evaluacion = new Evaluacion();
        evaluacion.setId(9);
        evaluacion.setTitulo("Evaluación de contraseñas");
        evaluacion.setPorcentajeAprobacion(70);

        Asignacion asignacion = new Asignacion();
        asignacion.setUsuario(ana);
        asignacion.setEvaluacion(evaluacion);
        asignacion.setTipo(Asignacion.Tipo.evaluacion);
        asignacion.setEstado(Asignacion.Estado.pendiente);
        when(asignacionRepository.findByUsuario_Id(10)).thenReturn(List.of(asignacion));

        DetalleEstudianteDTO.Capacitacion c = servicio.detalle(10, 1).capacitaciones().get(0);

        assertEquals(0, c.intentos());
        assertNull(c.mejorPuntaje());
        assertNull(c.aprobado());
        assertEquals("Pendiente", c.estadoTexto());
    }
}
