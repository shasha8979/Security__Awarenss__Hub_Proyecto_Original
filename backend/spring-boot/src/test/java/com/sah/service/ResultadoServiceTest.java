package com.sah.service;

import com.sah.dto.EstadisticaEvaluacionDTO;
import com.sah.dto.ResultadoIntentoDTO;
import com.sah.dto.ResumenResultadosDTO;
import com.sah.model.Curso;
import com.sah.model.Empresa;
import com.sah.model.Evaluacion;
import com.sah.model.IntentoEvaluacion;
import com.sah.model.Usuario;
import com.sah.repository.CursoRepository;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.PreguntaRepository;
import com.sah.repository.UsuarioRepository;
import com.sah.service.ResultadoService.FiltroResultados;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de resultados, estadísticas y exportación CSV.
 * Los intentos se arman en memoria: no se califica de nuevo, solo se leen.
 */
class ResultadoServiceTest {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 9, 0);

    private IntentoEvaluacionRepository intentoRepository;
    private UsuarioRepository usuarioRepository;
    private EvaluacionRepository evaluacionRepository;
    private CursoRepository cursoRepository;
    private ResultadoService servicio;

    @BeforeEach
    void preparar() {
        intentoRepository = mock(IntentoEvaluacionRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        evaluacionRepository = mock(EvaluacionRepository.class);
        cursoRepository = mock(CursoRepository.class);
        PreguntaRepository preguntaRepository = mock(PreguntaRepository.class);

        servicio = new ResultadoService(intentoRepository, usuarioRepository,
                evaluacionRepository, cursoRepository, preguntaRepository);

        when(preguntaRepository.contarPorEvaluacion()).thenReturn(List.<Object[]>of(new Object[]{3, 5L}));
    }

    /** Intento con id y fecha fijos (la entidad no tiene setters para ellos). */
    private static IntentoEvaluacion intento(int id, int usuario, int evaluacion,
                                             int correctas, int total, boolean aprobado, int minutos) {
        IntentoEvaluacion i = new IntentoEvaluacion(usuario, evaluacion, correctas, total,
                correctas * 100 / total, aprobado);
        ReflectionTestUtils.setField(i, "id", id);
        ReflectionTestUtils.setField(i, "fecha", BASE.plusMinutes(minutos));
        return i;
    }

    private static Usuario usuario(int id, String nombre, Integer empresaId) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombres(nombre);
        u.setApellidos("Pérez");
        u.setCorreo(nombre.toLowerCase() + "@empresa.com");
        if (empresaId != null) {
            Empresa e = new Empresa();
            e.setId(empresaId);
            e.setNombre("Empresa " + empresaId);
            u.setEmpresa(e);
        }
        return u;
    }

    private static Evaluacion evaluacion(int id, String titulo) {
        Evaluacion e = new Evaluacion();
        e.setId(id);
        e.setCursoId(1);
        e.setTitulo(titulo);
        e.setPorcentajeAprobacion(80);
        e.setEstado(Evaluacion.EstadoEvaluacion.activo);
        return e;
    }

    private void datosDeEjemplo() {
        // Ana (empresa 1): 2 intentos en la evaluación 3; aprueba en el segundo
        // Luis (empresa 2): 1 intento, no aprueba
        List<IntentoEvaluacion> intentos = List.of(
                intento(12, 21, 3, 3, 5, false, 30),
                intento(11, 20, 3, 5, 5, true, 20),
                intento(10, 20, 3, 2, 5, false, 10));

        Curso curso = new Curso();
        curso.setId(1);
        curso.setTitulo("Phishing");

        when(intentoRepository.findAllByOrderByFechaDescIdDesc()).thenReturn(intentos);
        when(intentoRepository.findByEvaluacionIdOrderByFechaDescIdDesc(3)).thenReturn(intentos);
        when(usuarioRepository.findAllById(any())).thenReturn(
                List.of(usuario(20, "Ana", 1), usuario(21, "Luis", 2)));
        when(evaluacionRepository.findAllById(any())).thenReturn(List.of(evaluacion(3, "Evaluación final")));
        when(evaluacionRepository.findAll(any(org.springframework.data.domain.Sort.class)))
                .thenReturn(List.of(evaluacion(3, "Evaluación final"), evaluacion(4, "Sin intentos")));
        when(cursoRepository.findAllById(any())).thenReturn(List.of(curso));
    }

    @Test
    @DisplayName("Numera los intentos por fecha y marca el de mayor puntaje como mejor")
    void numeraYMarcaElMejor() {
        IntentoEvaluacion primero = intento(1, 20, 3, 2, 5, false, 0);
        IntentoEvaluacion segundo = intento(2, 20, 3, 4, 5, true, 5);
        IntentoEvaluacion tercero = intento(3, 20, 3, 4, 5, true, 9);

        Map<IntentoEvaluacion, int[]> marcas =
                ResultadoService.marcarIntentos(List.of(tercero, segundo, primero));

        assertEquals(1, marcas.get(primero)[0]);
        assertEquals(2, marcas.get(segundo)[0]);
        assertEquals(3, marcas.get(tercero)[0]);
        // Empate en 80: el mejor es el primero que lo logró
        assertEquals(1, marcas.get(segundo)[1]);
        assertEquals(0, marcas.get(tercero)[1]);
        assertEquals(0, marcas.get(primero)[1]);
    }

    @Test
    @DisplayName("Lista todos los intentos con nombres de estudiante, empresa, evaluación y curso")
    void listaTodos() {
        datosDeEjemplo();

        List<ResultadoIntentoDTO> resultados = servicio.listarResultados(FiltroResultados.todos());

        assertEquals(3, resultados.size());
        ResultadoIntentoDTO luis = resultados.get(0);
        assertEquals("Luis Pérez", luis.estudiante());
        assertEquals("Empresa 2", luis.empresa());
        assertEquals("Evaluación final", luis.evaluacion());
        assertEquals("Phishing", luis.curso());
        assertEquals(60, luis.puntaje());
        assertTrue(luis.mejorIntento());

        ResultadoIntentoDTO anaSegundo = resultados.get(1);
        assertEquals(2, anaSegundo.numeroIntento());
        assertTrue(anaSegundo.aprobado());
        assertTrue(anaSegundo.mejorIntento());
    }

    @Test
    @DisplayName("Filtra por empresa, por resultado y por mejor intento")
    void filtros() {
        datosDeEjemplo();

        assertEquals(2, servicio.listarResultados(new FiltroResultados(null, 1, null, false)).size());
        assertEquals(1, servicio.listarResultados(new FiltroResultados(3, null, true, false)).size());
        assertEquals(2, servicio.listarResultados(new FiltroResultados(null, null, null, true)).size());
        assertEquals(0, servicio.listarResultados(new FiltroResultados(null, 2, true, false)).size());
    }

    @Test
    @DisplayName("Estadísticas: aprobado si aprobó al menos un intento; evaluaciones sin intentos en cero")
    void estadisticas() {
        datosDeEjemplo();

        List<EstadisticaEvaluacionDTO> filas = servicio.estadisticasPorEvaluacion();

        assertEquals(2, filas.size());
        EstadisticaEvaluacionDTO e = filas.get(0);
        assertEquals(5, e.preguntas());
        assertEquals(2, e.estudiantes());
        assertEquals(3, e.intentos());
        assertEquals(1, e.aprobados());
        assertEquals(50, e.porcentajeAprobados());
        assertEquals(67, e.promedioPuntaje());   // (60 + 100 + 40) / 3
        assertEquals(80, e.promedioMejor());     // (100 + 60) / 2
        assertEquals(100, e.puntajeMaximo());
        assertEquals(1.5, e.intentosPorEstudiante());

        EstadisticaEvaluacionDTO vacia = filas.get(1);
        assertEquals(0, vacia.intentos());
        assertEquals(0, vacia.porcentajeAprobados());
        assertEquals(0, vacia.preguntas());
    }

    @Test
    @DisplayName("Resumen general de resultados")
    void resumen() {
        datosDeEjemplo();

        ResumenResultadosDTO r = servicio.resumen();

        assertEquals(3, r.intentos());
        assertEquals(2, r.presentaciones());
        assertEquals(1, r.aprobadas());
        assertEquals(2, r.estudiantes());
        assertEquals(50, r.porcentajeAprobadas());
    }

    @Test
    @DisplayName("Sin intentos, todo queda en cero y la lista vacía")
    void sinDatos() {
        when(intentoRepository.findAllByOrderByFechaDescIdDesc()).thenReturn(List.of());

        assertTrue(servicio.listarResultados(null).isEmpty());
        ResumenResultadosDTO r = servicio.resumen();
        assertEquals(0, r.intentos());
        assertEquals(0, r.porcentajeAprobadas());
    }

    @Test
    @DisplayName("El CSV lleva BOM, separador ; y una fila por intento")
    void exportarCsv() {
        datosDeEjemplo();

        String csv = servicio.exportarResultadosCsv(FiltroResultados.todos());
        String[] lineas = csv.split("\n");

        assertTrue(csv.startsWith("﻿Fecha;Estudiante;"));
        assertEquals(4, lineas.length);
        assertTrue(lineas[1].startsWith("2026-12-01 09:30;Luis Pérez;luis@empresa.com;Empresa 2;"));
        assertTrue(lineas[1].endsWith(";1;3;5;60;No;Sí"));

        String estadisticas = servicio.exportarEstadisticasCsv();
        assertTrue(estadisticas.contains("Evaluación final;Phishing;activo;80;5;2;3;1;50;67;80;100"));
    }

    @Test
    @DisplayName("Las celdas con ; o comillas van entre comillas")
    void celdaCsv() {
        assertEquals("\"a;b\"", ResultadoService.celda("a;b"));
        assertEquals("\"di \"\"hola\"\"\"", ResultadoService.celda("di \"hola\""));
        assertEquals("", ResultadoService.celda(null));
        assertFalse(ResultadoService.celda("simple").startsWith("\""));
    }
}
