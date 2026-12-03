package com.sah.service;

import com.sah.dto.ResultadoEvaluacionDTO;
import com.sah.dto.RutaCursoDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Asignacion;
import com.sah.model.Curso;
import com.sah.model.Evaluacion;
import com.sah.model.IntentoEvaluacion;
import com.sah.model.Leccion;
import com.sah.model.LeccionCompletada;
import com.sah.model.Modulo;
import com.sah.model.Opcion;
import com.sah.model.Pregunta;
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
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reglas de la ruta de aprendizaje, con repositorios simulados:
 * 2 módulos (2 + 1 lecciones) y una evaluación de 2 preguntas, aprobación 50 %.
 */
class RutaAprendizajeServiceTest {

    private static final String CORREO = "ana@empresa.com";

    private AsignacionRepository asignacionRepository;
    private UsuarioRepository usuarioRepository;
    private PreguntaRepository preguntaRepository;
    private LeccionCompletadaRepository completadaRepository;
    private IntentoEvaluacionRepository intentoRepository;
    private RutaAprendizajeService servicio;

    private Usuario estudiante;
    private Asignacion asignacion;
    private Set<Integer> completadas;

    @BeforeEach
    void preparar() {
        asignacionRepository = mock(AsignacionRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        ModuloRepository moduloRepository = mock(ModuloRepository.class);
        EvaluacionRepository evaluacionRepository = mock(EvaluacionRepository.class);
        preguntaRepository = mock(PreguntaRepository.class);
        completadaRepository = mock(LeccionCompletadaRepository.class);
        intentoRepository = mock(IntentoEvaluacionRepository.class);

        servicio = new RutaAprendizajeService(asignacionRepository, usuarioRepository,
                moduloRepository, evaluacionRepository, preguntaRepository,
                completadaRepository, intentoRepository);

        estudiante = usuario(10, CORREO, "empleado");
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(estudiante));

        Curso curso = new Curso();
        curso.setId(1);
        curso.setTitulo("Phishing");
        curso.setDescripcion("Ruta");
        curso.setDuracion(2);

        asignacion = new Asignacion();
        asignacion.setId(100);
        asignacion.setUsuario(estudiante);
        asignacion.setTipo(Asignacion.Tipo.curso);
        asignacion.setCurso(curso);
        asignacion.setEstado(Asignacion.Estado.pendiente);
        when(asignacionRepository.findById(100)).thenReturn(Optional.of(asignacion));

        when(moduloRepository.findByCursoIdOrderByOrdenAsc(1)).thenReturn(List.of(
                modulo(1, leccion(11, 1), leccion(12, 2)),
                modulo(2, leccion(21, 1))));

        Evaluacion evaluacion = new Evaluacion();
        evaluacion.setId(50);
        evaluacion.setCursoId(1);
        evaluacion.setTitulo("Final");
        evaluacion.setDescripcion("Final");
        evaluacion.setPorcentajeAprobacion(50);
        evaluacion.setEstado(Evaluacion.EstadoEvaluacion.activo);
        when(evaluacionRepository.findByCursoIdOrderByIdAsc(1)).thenReturn(List.of(evaluacion));
        when(preguntaRepository.existsByEvaluacionId(50)).thenReturn(true);
        when(preguntaRepository.findByEvaluacionIdOrderByOrdenAsc(50)).thenReturn(List.of(
                pregunta(1, 101, 102),     // correcta: 101
                pregunta(2, 201, 202)));   // correcta: 201

        // Lecciones terminadas: el simulador refleja lo que se guarda
        completadas = new HashSet<>();
        when(completadaRepository.idsCompletadas(eq(10), anyCollection()))
                .thenAnswer(i -> new HashSet<>(completadas));
        when(completadaRepository.save(any(LeccionCompletada.class))).thenAnswer(i -> {
            completadas.add(i.<LeccionCompletada>getArgument(0).getLeccionId());
            return i.getArgument(0);
        });
        when(intentoRepository.findByUsuarioIdAndEvaluacionIdOrderByFechaDescIdDesc(anyInt(), anyInt()))
                .thenReturn(List.of());
    }

    @Test
    @DisplayName("Al inicio solo la primera lección está disponible y la evaluación bloqueada")
    void rutaInicial() {
        RutaCursoDTO ruta = servicio.verRuta(100, CORREO);

        assertEquals(3, ruta.totalLecciones());
        assertEquals(11, ruta.siguienteLeccionId());
        assertEquals("disponible", ruta.modulos().get(0).lecciones().get(0).estado());
        assertEquals("bloqueada", ruta.modulos().get(0).lecciones().get(1).estado());
        assertEquals("bloqueado", ruta.modulos().get(1).estado());
        assertFalse(ruta.evaluacion().disponible());
        assertEquals(0, ruta.porcentaje());
    }

    @Test
    @DisplayName("No se puede abrir ni completar una lección bloqueada")
    void leccionBloqueada() {
        assertThrows(IllegalArgumentException.class, () -> servicio.verLeccion(100, 12, CORREO));
        assertThrows(IllegalArgumentException.class, () -> servicio.completarLeccion(100, 21, CORREO));
        verify(completadaRepository, never()).save(any());
    }

    @Test
    @DisplayName("Completar lecciones en orden desbloquea la siguiente y pasa la asignación a progreso")
    void avanceEnOrden() {
        assertEquals(12, servicio.completarLeccion(100, 11, CORREO));
        assertEquals(Asignacion.Estado.progreso, asignacion.getEstado());

        assertEquals(21, servicio.completarLeccion(100, 12, CORREO));   // cruza al módulo 2
        assertNull(servicio.completarLeccion(100, 21, CORREO));         // era la última

        RutaCursoDTO ruta = servicio.verRuta(100, CORREO);
        assertTrue(ruta.evaluacion().disponible());
        assertNull(ruta.siguienteLeccionId());
        // Con evaluación pendiente el curso no llega al 100 %
        assertEquals(Asignacion.Estado.progreso, asignacion.getEstado());
        assertEquals(75, ruta.porcentaje());
    }

    @Test
    @DisplayName("La evaluación exige terminar todas las lecciones")
    void evaluacionBloqueada() {
        servicio.completarLeccion(100, 11, CORREO);

        assertThrows(IllegalArgumentException.class, () -> servicio.verCuestionario(100, CORREO));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.calificar(100, Map.of(1, 101, 2, 201), CORREO));
    }

    @Test
    @DisplayName("Reprobar guarda el intento, no completa y no revela la respuesta correcta")
    void reprobar() {
        terminarLecciones();

        ResultadoEvaluacionDTO r = servicio.calificar(100, Map.of(1, 102, 2, 202), CORREO);

        assertFalse(r.aprobado());
        assertEquals(0, r.puntaje());
        assertNull(r.revision().get(0).respuestaCorrecta());
        assertEquals(Asignacion.Estado.progreso, asignacion.getEstado());
        verify(intentoRepository).save(any(IntentoEvaluacion.class));
    }

    @Test
    @DisplayName("Aprobar con la nota mínima completa la asignación")
    void aprobar() {
        terminarLecciones();

        ResultadoEvaluacionDTO r = servicio.calificar(100, Map.of(1, 101, 2, 202), CORREO);

        assertTrue(r.aprobado());
        assertEquals(50, r.puntaje());
        assertEquals("Opción 201", r.revision().get(1).respuestaCorrecta());
        assertEquals(Asignacion.Estado.completado, asignacion.getEstado());

        ArgumentCaptor<IntentoEvaluacion> intento = ArgumentCaptor.forClass(IntentoEvaluacion.class);
        verify(intentoRepository).save(intento.capture());
        assertEquals(1, intento.getValue().getCorrectas());
        assertTrue(intento.getValue().getAprobado());

        // Una vez aprobada no se vuelve a presentar
        assertThrows(IllegalArgumentException.class,
                () -> servicio.calificar(100, Map.of(1, 101, 2, 201), CORREO));
    }

    @Test
    @DisplayName("Rechaza respuestas incompletas o de otra pregunta")
    void respuestasInvalidas() {
        terminarLecciones();

        assertThrows(IllegalArgumentException.class,
                () -> servicio.calificar(100, Map.of(1, 101), CORREO));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.calificar(100, Map.of(1, 201, 2, 201), CORREO));
        verify(intentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Asignación ajena responde 'no existe'; otro rol, acceso denegado")
    void permisos() {
        Usuario otro = usuario(11, "luis@empresa.com", "empleado");
        when(usuarioRepository.findByCorreo("luis@empresa.com")).thenReturn(Optional.of(otro));
        assertThrows(RecursoNoEncontradoException.class,
                () -> servicio.verRuta(100, "luis@empresa.com"));

        Usuario admin = usuario(1, "admin@sah.com", "admin");
        when(usuarioRepository.findByCorreo("admin@sah.com")).thenReturn(Optional.of(admin));
        assertThrows(AccesoDenegadoException.class,
                () -> servicio.verRuta(100, "admin@sah.com"));
    }

    @Test
    @DisplayName("Con ruta, la asignación no se completa con el botón manual")
    void tieneRuta() {
        assertTrue(servicio.tieneRuta(asignacion));
    }

    // ---------- Datos de prueba ----------

    private void terminarLecciones() {
        servicio.completarLeccion(100, 11, CORREO);
        servicio.completarLeccion(100, 12, CORREO);
        servicio.completarLeccion(100, 21, CORREO);
    }

    private static Usuario usuario(int id, String correo, String rol) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setCorreo(correo);
        u.setRol(rol);
        u.setEstado("activo");
        return u;
    }

    private static Modulo modulo(int orden, Leccion... lecciones) {
        Modulo m = new Modulo();
        m.setId(orden);
        m.setCursoId(1);
        m.setOrden(orden);
        m.setTitulo("Módulo " + orden);
        m.setDescripcion("Descripción");
        List<Leccion> lista = new ArrayList<>(List.of(lecciones));
        lista.forEach(l -> l.setModulo(m));
        m.setLecciones(lista);
        return m;
    }

    private static Leccion leccion(int id, int orden) {
        Leccion l = new Leccion();
        l.setId(id);
        l.setOrden(orden);
        l.setTitulo("Lección " + id);
        l.setContenido("Texto");
        l.setMinutos(5);
        return l;
    }

    /** Pregunta con dos opciones; la primera es la correcta. */
    private static Pregunta pregunta(int id, int correcta, int incorrecta) {
        Pregunta p = new Pregunta();
        p.setId(id);
        p.setEvaluacionId(50);
        p.setOrden(id);
        p.setEnunciado("Pregunta " + id);
        p.setOpciones(List.of(opcion(correcta, true, p), opcion(incorrecta, false, p)));
        return p;
    }

    private static Opcion opcion(int id, boolean correcta, Pregunta pregunta) {
        Opcion o = new Opcion();
        o.setId(id);
        o.setTexto("Opción " + id);
        o.setEsCorrecta(correcta);
        o.setPregunta(pregunta);
        return o;
    }
}
