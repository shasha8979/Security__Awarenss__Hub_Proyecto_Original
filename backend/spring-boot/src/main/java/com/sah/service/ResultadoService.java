package com.sah.service;

import com.sah.dto.EstadisticaEvaluacionDTO;
import com.sah.dto.ResultadoIntentoDTO;
import com.sah.dto.ResumenResultadosDTO;
import com.sah.model.Curso;
import com.sah.model.Evaluacion;
import com.sah.model.IntentoEvaluacion;
import com.sah.model.Usuario;
import com.sah.repository.CursoRepository;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.PreguntaRepository;
import com.sah.repository.UsuarioRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resultados de las evaluaciones y seguimiento del aprendizaje.
 *
 * La fuente es intentos_evaluacion (migración 002): cada vez que un
 * estudiante envía una evaluación, RutaAprendizajeService.calificar guarda
 * correctas, total, puntaje (0 a 100) y si aprobó. Este servicio solo lee
 * esos registros: no vuelve a calificar ni cambia la nota.
 *
 * No se guarda qué opción eligió el estudiante en cada pregunta, así que
 * no hay detalle por respuesta.
 */
@Service
@Transactional(readOnly = true)
public class ResultadoService {

    private static final DateTimeFormatter FECHA_CSV = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final IntentoEvaluacionRepository intentoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final CursoRepository cursoRepository;
    private final PreguntaRepository preguntaRepository;

    public ResultadoService(
            IntentoEvaluacionRepository intentoRepository,
            UsuarioRepository usuarioRepository,
            EvaluacionRepository evaluacionRepository,
            CursoRepository cursoRepository,
            PreguntaRepository preguntaRepository) {
        this.intentoRepository = intentoRepository;
        this.usuarioRepository = usuarioRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.cursoRepository = cursoRepository;
        this.preguntaRepository = preguntaRepository;
    }

    /** Filtros de la consulta de resultados; null = sin filtro. */
    public record FiltroResultados(
            Integer evaluacionId,
            Integer empresaId,
            Boolean aprobado,
            boolean soloMejorIntento) {

        public static FiltroResultados todos() {
            return new FiltroResultados(null, null, null, false);
        }
    }

    // ============================================================
    // RESULTADOS (un registro por intento)
    // ============================================================

    public List<ResultadoIntentoDTO> listarResultados(FiltroResultados filtro) {

        FiltroResultados f = filtro == null ? FiltroResultados.todos() : filtro;

        List<IntentoEvaluacion> intentos = f.evaluacionId() == null
                ? intentoRepository.findAllByOrderByFechaDescIdDesc()
                : intentoRepository.findByEvaluacionIdOrderByFechaDescIdDesc(f.evaluacionId());

        if (intentos.isEmpty()) {
            return List.of();
        }

        Map<IntentoEvaluacion, int[]> marcas = marcarIntentos(intentos);

        Map<Integer, Usuario> usuarios = porId(usuarioRepository.findAllById(
                intentos.stream().map(IntentoEvaluacion::getUsuarioId).distinct().toList()), Usuario::getId);
        Map<Integer, Evaluacion> evaluaciones = porId(evaluacionRepository.findAllById(
                intentos.stream().map(IntentoEvaluacion::getEvaluacionId).distinct().toList()), Evaluacion::getId);
        Map<Integer, Curso> cursos = porId(cursoRepository.findAllById(
                evaluaciones.values().stream().map(Evaluacion::getCursoId).distinct().toList()), Curso::getId);

        List<ResultadoIntentoDTO> resultado = new ArrayList<>();

        for (IntentoEvaluacion intento : intentos) {

            int[] marca = marcas.get(intento);
            boolean mejor = marca[1] == 1;

            if (f.soloMejorIntento() && !mejor) {
                continue;
            }
            if (f.aprobado() != null && !f.aprobado().equals(intento.getAprobado())) {
                continue;
            }

            Usuario usuario = usuarios.get(intento.getUsuarioId());
            Integer empresaId = usuario == null || usuario.getEmpresa() == null
                    ? null : usuario.getEmpresa().getId();

            if (f.empresaId() != null && !f.empresaId().equals(empresaId)) {
                continue;
            }

            Evaluacion evaluacion = evaluaciones.get(intento.getEvaluacionId());
            Curso curso = evaluacion == null ? null : cursos.get(evaluacion.getCursoId());

            resultado.add(new ResultadoIntentoDTO(
                    intento.getId(),
                    intento.getFecha(),
                    intento.getUsuarioId(),
                    usuario == null ? "Usuario " + intento.getUsuarioId()
                            : usuario.getNombres() + " " + usuario.getApellidos(),
                    usuario == null ? "" : usuario.getCorreo(),
                    empresaId,
                    empresaId == null ? "Sin empresa" : usuario.getEmpresa().getNombre(),
                    intento.getEvaluacionId(),
                    evaluacion == null ? "Evaluación " + intento.getEvaluacionId() : evaluacion.getTitulo(),
                    curso == null ? "" : curso.getTitulo(),
                    marca[0],
                    intento.getCorrectas(),
                    intento.getTotal(),
                    intento.getPuntaje(),
                    Boolean.TRUE.equals(intento.getAprobado()),
                    mejor));
        }

        return resultado;
    }

    /**
     * Para cada intento devuelve {número de intento, 1 si es el mejor}.
     * Se agrupa por (estudiante, evaluación); el número sale del orden por
     * fecha y el mejor es el de mayor puntaje (si empatan, el primero).
     */
    static Map<IntentoEvaluacion, int[]> marcarIntentos(List<IntentoEvaluacion> intentos) {

        Map<IntentoEvaluacion, int[]> marcas = new IdentityHashMap<>();

        Map<String, List<IntentoEvaluacion>> grupos = intentos.stream()
                .collect(Collectors.groupingBy(i -> i.getUsuarioId() + "-" + i.getEvaluacionId()));

        Comparator<IntentoEvaluacion> cronologico = Comparator
                .comparing(IntentoEvaluacion::getFecha, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(IntentoEvaluacion::getId, Comparator.nullsFirst(Comparator.naturalOrder()));

        for (List<IntentoEvaluacion> grupo : grupos.values()) {

            List<IntentoEvaluacion> ordenados = grupo.stream().sorted(cronologico).toList();
            IntentoEvaluacion mejor = null;

            for (int i = 0; i < ordenados.size(); i++) {
                IntentoEvaluacion intento = ordenados.get(i);
                marcas.put(intento, new int[]{i + 1, 0});
                if (mejor == null || intento.getPuntaje() > mejor.getPuntaje()) {
                    mejor = intento;
                }
            }

            marcas.get(mejor)[1] = 1;
        }

        return marcas;
    }

    // ============================================================
    // ESTADÍSTICAS (una fila por evaluación)
    // ============================================================

    public List<EstadisticaEvaluacionDTO> estadisticasPorEvaluacion() {

        List<Evaluacion> evaluaciones = evaluacionRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));

        Map<Integer, Curso> cursos = porId(cursoRepository.findAllById(
                evaluaciones.stream().map(Evaluacion::getCursoId).distinct().toList()), Curso::getId);

        Map<Integer, Long> preguntas = new HashMap<>();
        for (Object[] fila : preguntaRepository.contarPorEvaluacion()) {
            preguntas.put((Integer) fila[0], (Long) fila[1]);
        }

        Map<Integer, List<IntentoEvaluacion>> intentosPorEvaluacion = intentoRepository
                .findAllByOrderByFechaDescIdDesc().stream()
                .collect(Collectors.groupingBy(IntentoEvaluacion::getEvaluacionId));

        List<EstadisticaEvaluacionDTO> filas = new ArrayList<>();

        for (Evaluacion evaluacion : evaluaciones) {
            Curso curso = cursos.get(evaluacion.getCursoId());
            filas.add(calcular(
                    evaluacion,
                    curso == null ? "" : curso.getTitulo(),
                    preguntas.getOrDefault(evaluacion.getId(), 0L),
                    intentosPorEvaluacion.getOrDefault(evaluacion.getId(), List.of())));
        }

        return filas;
    }

    /** Estadística de una evaluación a partir de sus intentos. */
    static EstadisticaEvaluacionDTO calcular(
            Evaluacion evaluacion, String curso, long preguntas, List<IntentoEvaluacion> intentos) {

        Map<Integer, List<IntentoEvaluacion>> porEstudiante = intentos.stream()
                .collect(Collectors.groupingBy(IntentoEvaluacion::getUsuarioId));

        long aprobados = porEstudiante.values().stream()
                .filter(lista -> lista.stream().anyMatch(i -> Boolean.TRUE.equals(i.getAprobado())))
                .count();

        int promedio = (int) Math.round(intentos.stream()
                .mapToInt(IntentoEvaluacion::getPuntaje).average().orElse(0));

        int promedioMejor = (int) Math.round(porEstudiante.values().stream()
                .mapToInt(lista -> lista.stream().mapToInt(IntentoEvaluacion::getPuntaje).max().orElse(0))
                .average().orElse(0));

        int maximo = intentos.stream().mapToInt(IntentoEvaluacion::getPuntaje).max().orElse(0);

        return new EstadisticaEvaluacionDTO(
                evaluacion.getId(),
                evaluacion.getTitulo(),
                curso,
                evaluacion.getEstado() == null ? "" : evaluacion.getEstado().name(),
                evaluacion.getPorcentajeAprobacion() == null ? 0 : evaluacion.getPorcentajeAprobacion(),
                preguntas,
                porEstudiante.size(),
                intentos.size(),
                aprobados,
                promedio,
                promedioMejor,
                maximo);
    }

    public ResumenResultadosDTO resumen() {

        List<IntentoEvaluacion> intentos = intentoRepository.findAllByOrderByFechaDescIdDesc();

        Map<String, List<IntentoEvaluacion>> presentaciones = intentos.stream()
                .collect(Collectors.groupingBy(i -> i.getUsuarioId() + "-" + i.getEvaluacionId()));

        long aprobadas = presentaciones.values().stream()
                .filter(lista -> lista.stream().anyMatch(i -> Boolean.TRUE.equals(i.getAprobado())))
                .count();

        long estudiantes = intentos.stream().map(IntentoEvaluacion::getUsuarioId).distinct().count();

        int promedio = (int) Math.round(intentos.stream()
                .mapToInt(IntentoEvaluacion::getPuntaje).average().orElse(0));

        return new ResumenResultadosDTO(intentos.size(), presentaciones.size(), aprobadas, estudiantes, promedio);
    }

    // ============================================================
    // EXPORTACIÓN CSV (mismo formato que ReporteService.exportarCsv:
    // separador ";" y BOM UTF-8 para que Excel abra bien tildes y ñ)
    // ============================================================

    public String exportarResultadosCsv(FiltroResultados filtro) {

        StringBuilder csv = new StringBuilder("﻿");
        csv.append("Fecha;Estudiante;Correo;Empresa;Evaluación;Curso;Intento;Correctas;Total;Puntaje;Aprobado;Mejor intento\n");

        for (ResultadoIntentoDTO r : listarResultados(filtro)) {
            csv.append(r.fecha() == null ? "" : r.fecha().format(FECHA_CSV)).append(';')
                    .append(celda(r.estudiante())).append(';')
                    .append(celda(r.correo())).append(';')
                    .append(celda(r.empresa())).append(';')
                    .append(celda(r.evaluacion())).append(';')
                    .append(celda(r.curso())).append(';')
                    .append(r.numeroIntento()).append(';')
                    .append(r.correctas()).append(';')
                    .append(r.total()).append(';')
                    .append(r.puntaje()).append(';')
                    .append(r.aprobado() ? "Sí" : "No").append(';')
                    .append(r.mejorIntento() ? "Sí" : "No").append('\n');
        }

        return csv.toString();
    }

    public String exportarEstadisticasCsv() {

        StringBuilder csv = new StringBuilder("﻿");
        csv.append("Evaluación;Curso;Estado;% para aprobar;Preguntas;Estudiantes;Intentos;"
                + "Aprobados;% aprobados;Puntaje promedio;Promedio mejor intento;Puntaje máximo\n");

        for (EstadisticaEvaluacionDTO e : estadisticasPorEvaluacion()) {
            csv.append(celda(e.evaluacion())).append(';')
                    .append(celda(e.curso())).append(';')
                    .append(e.estado()).append(';')
                    .append(e.porcentajeAprobacion()).append(';')
                    .append(e.preguntas()).append(';')
                    .append(e.estudiantes()).append(';')
                    .append(e.intentos()).append(';')
                    .append(e.aprobados()).append(';')
                    .append(e.porcentajeAprobados()).append(';')
                    .append(e.promedioPuntaje()).append(';')
                    .append(e.promedioMejor()).append(';')
                    .append(e.puntajeMaximo()).append('\n');
        }

        return csv.toString();
    }

    /** Texto entre comillas si contiene ; comillas o saltos de línea. */
    static String celda(String texto) {
        if (texto == null) {
            return "";
        }
        if (texto.contains(";") || texto.contains("\"") || texto.contains("\n")) {
            return "\"" + texto.replace("\"", "\"\"") + "\"";
        }
        return texto;
    }

    private static <T> Map<Integer, T> porId(List<T> lista, Function<T, Integer> id) {
        return lista.stream().filter(Objects::nonNull)
                .collect(Collectors.toMap(id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
