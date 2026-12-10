package com.sah.service;

import com.sah.dto.ConsolaEmpresaDTO;
import com.sah.dto.ConsolaEmpresaDTO.ActividadDia;
import com.sah.dto.ConsolaEmpresaDTO.AvanceCapacitacion;
import com.sah.dto.ConsolaEmpresaDTO.EstudianteRiesgo;
import com.sah.dto.ConsolaEmpresaDTO.Evento;
import com.sah.dto.ConsolaEmpresaDTO.Indicadores;
import com.sah.dto.ConsolaEmpresaDTO.Segmento;
import com.sah.model.Asignacion;
import com.sah.model.Evaluacion;
import com.sah.model.IntentoEvaluacion;
import com.sah.model.Leccion;
import com.sah.model.LeccionCompletada;
import com.sah.model.Modulo;
import com.sah.model.Usuario;
import com.sah.repository.AsignacionRepository;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.LeccionCompletadaRepository;
import com.sah.repository.ModuloRepository;
import com.sah.repository.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Consola de seguimiento del administrador de empresa: indicadores,
 * gráficas y registro de eventos de los estudiantes de SU empresa.
 *
 * Solo lee datos; recibe el id de la empresa del usuario que inició
 * sesión (nunca uno elegido por el navegador).
 */
@Service
@Transactional(readOnly = true)
public class ConsolaEmpresaService {

    /** Días que muestra la gráfica de actividad. */
    static final int DIAS_ACTIVIDAD = 14;

    /** Líneas que muestra el registro de eventos. */
    static final int MAX_EVENTOS = 30;

    private static final String ROL_ESTUDIANTE = "empleado";

    private final UsuarioRepository usuarioRepository;
    private final AsignacionRepository asignacionRepository;
    private final IntentoEvaluacionRepository intentoRepository;
    private final LeccionCompletadaRepository leccionCompletadaRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final ModuloRepository moduloRepository;

    public ConsolaEmpresaService(
            UsuarioRepository usuarioRepository,
            AsignacionRepository asignacionRepository,
            IntentoEvaluacionRepository intentoRepository,
            LeccionCompletadaRepository leccionCompletadaRepository,
            EvaluacionRepository evaluacionRepository,
            ModuloRepository moduloRepository) {

        this.usuarioRepository = usuarioRepository;
        this.asignacionRepository = asignacionRepository;
        this.intentoRepository = intentoRepository;
        this.leccionCompletadaRepository = leccionCompletadaRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.moduloRepository = moduloRepository;
    }

    public ConsolaEmpresaDTO generar(Integer empresaId, String nombreEmpresa) {

        List<Usuario> estudiantes = empresaId == null
                ? List.of()
                : usuarioRepository.findByEmpresa_IdAndRol(empresaId, ROL_ESTUDIANTE);
        Map<Integer, Usuario> porId = estudiantes.stream()
                .collect(Collectors.toMap(Usuario::getId, Function.identity()));

        List<Asignacion> asignaciones = empresaId == null
                ? List.of()
                : asignacionRepository.findByUsuario_Empresa_Id(empresaId).stream()
                        .filter(a -> porId.containsKey(a.getUsuario().getId()))
                        .toList();

        Set<Integer> ids = porId.keySet();
        List<IntentoEvaluacion> intentos = ids.isEmpty()
                ? List.of() : intentoRepository.findByUsuarioIdIn(ids);
        List<LeccionCompletada> lecciones = ids.isEmpty()
                ? List.of() : leccionCompletadaRepository.findByUsuarioIdIn(ids);

        Map<Integer, String> titulosEvaluacion = evaluacionRepository.findAll().stream()
                .collect(Collectors.toMap(Evaluacion::getId, Evaluacion::getTitulo));
        Map<Integer, String> titulosLeccion = titulosDeLecciones();

        // Último intento de cada estudiante en cada evaluación: es su nota vigente
        List<IntentoEvaluacion> vigentes = intentos.stream()
                .collect(Collectors.toMap(
                        i -> i.getUsuarioId() + ":" + i.getEvaluacionId(),
                        Function.identity(),
                        (a, b) -> esPosterior(a, b) ? a : b))
                .values().stream().toList();

        List<EstudianteRiesgo> filas = filasEstudiantes(estudiantes, asignaciones, intentos, lecciones);

        long completadas = contar(asignaciones, Asignacion.Estado.completado);
        long enProgreso = contar(asignaciones, Asignacion.Estado.progreso);
        long pendientes = contar(asignaciones, Asignacion.Estado.pendiente);

        Indicadores indicadores = new Indicadores(
                porcentaje(completadas, asignaciones.size()),
                estudiantes.size(),
                estudiantes.stream().filter(u -> "activo".equals(u.getEstado())).count(),
                asignaciones.size(),
                completadas,
                enProgreso,
                pendientes,
                lecciones.size(),
                vigentes.size(),
                (int) Math.round(vigentes.stream()
                        .mapToInt(IntentoEvaluacion::getPuntaje).average().orElse(0)),
                porcentaje(vigentes.stream().filter(i -> Boolean.TRUE.equals(i.getAprobado())).count(),
                        vigentes.size()),
                filas.stream().filter(f -> "critico".equals(f.nivel())).count()
        );

        return new ConsolaEmpresaDTO(
                nombreEmpresa,
                indicadores,
                segmentos(List.of(
                        new Object[]{"completado", "Completadas", completadas},
                        new Object[]{"progreso", "En progreso", enProgreso},
                        new Object[]{"pendiente", "Pendientes", pendientes})),
                segmentos(List.of(
                        new Object[]{"al-dia", "Al día", contarNivel(filas, "al-dia")},
                        new Object[]{"avanzando", "Avanzando", contarNivel(filas, "avanzando")},
                        new Object[]{"riesgo", "En riesgo", contarNivel(filas, "riesgo")},
                        new Object[]{"critico", "Crítico", contarNivel(filas, "critico")},
                        new Object[]{"sin-asignar", "Sin asignar", contarNivel(filas, "sin-asignar")})),
                porCapacitacion(asignaciones),
                actividad(intentos, lecciones),
                eventos(asignaciones, intentos, lecciones, porId, titulosEvaluacion, titulosLeccion),
                filas
        );
    }

    // ---------- Estudiantes y nivel de riesgo ----------

    private List<EstudianteRiesgo> filasEstudiantes(
            List<Usuario> estudiantes,
            List<Asignacion> asignaciones,
            List<IntentoEvaluacion> intentos,
            List<LeccionCompletada> lecciones) {

        Map<Integer, List<Asignacion>> asignacionesPorUsuario = asignaciones.stream()
                .collect(Collectors.groupingBy(a -> a.getUsuario().getId()));

        Map<Integer, LocalDateTime> ultima = new HashMap<>();
        intentos.stream().filter(i -> i.getFecha() != null)
                .forEach(i -> ultima.merge(i.getUsuarioId(), i.getFecha(), ConsolaEmpresaService::max));
        lecciones.stream().filter(l -> l.getFecha() != null)
                .forEach(l -> ultima.merge(l.getUsuarioId(), l.getFecha(), ConsolaEmpresaService::max));

        return estudiantes.stream()
                .map(u -> {
                    List<Asignacion> lista = asignacionesPorUsuario.getOrDefault(u.getId(), List.of());
                    long hechas = contar(lista, Asignacion.Estado.completado);
                    int pct = porcentaje(hechas, lista.size());
                    String nivel = nivel(lista.size(), pct);
                    return new EstudianteRiesgo(
                            u.getNombres() + " " + u.getApellidos(),
                            u.getCorreo(),
                            "activo".equals(u.getEstado()),
                            lista.size(),
                            hechas,
                            pct,
                            nivel,
                            etiquetaNivel(nivel),
                            ultima.get(u.getId()));
                })
                // Primero los que más atención necesitan
                .sorted(Comparator.comparingInt((EstudianteRiesgo f) -> ordenNivel(f.nivel()))
                        .thenComparingInt(EstudianteRiesgo::porcentaje)
                        .thenComparing(EstudianteRiesgo::nombre, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Nivel según el % completado: 0 % crítico, menos de 50 % en riesgo,
     * menos de 100 % avanzando, 100 % al día. Sin asignaciones: aparte.
     */
    static String nivel(long asignaciones, int porcentaje) {
        if (asignaciones == 0) {
            return "sin-asignar";
        }
        if (porcentaje == 0) {
            return "critico";
        }
        if (porcentaje < 50) {
            return "riesgo";
        }
        return porcentaje < 100 ? "avanzando" : "al-dia";
    }

    private static String etiquetaNivel(String nivel) {
        return switch (nivel) {
            case "critico" -> "Crítico";
            case "riesgo" -> "En riesgo";
            case "avanzando" -> "Avanzando";
            case "al-dia" -> "Al día";
            default -> "Sin asignar";
        };
    }

    private static int ordenNivel(String nivel) {
        return List.of("critico", "riesgo", "avanzando", "al-dia", "sin-asignar").indexOf(nivel);
    }

    // ---------- Gráficas ----------

    /** Convierte {clave, etiqueta, cantidad} en porciones de torta (0-100). */
    static List<Segmento> segmentos(List<Object[]> datos) {
        long total = datos.stream().mapToLong(d -> (long) d[2]).sum();
        List<Segmento> resultado = new ArrayList<>();
        double inicio = 0;
        for (Object[] d : datos) {
            long cantidad = (long) d[2];
            double pct = total == 0 ? 0 : cantidad * 100.0 / total;
            resultado.add(new Segmento((String) d[0], (String) d[1], cantidad, pct, inicio));
            inicio += pct;
        }
        return resultado;
    }

    private List<AvanceCapacitacion> porCapacitacion(List<Asignacion> asignaciones) {
        Map<String, List<Asignacion>> grupos = new LinkedHashMap<>();
        Map<String, String> tipos = new HashMap<>();
        for (Asignacion a : asignaciones) {
            boolean esCurso = a.getTipo() == Asignacion.Tipo.curso;
            String titulo = esCurso
                    ? (a.getCurso() == null ? "Curso" : a.getCurso().getTitulo())
                    : (a.getEvaluacion() == null ? "Evaluación" : a.getEvaluacion().getTitulo());
            grupos.computeIfAbsent(titulo, t -> new ArrayList<>()).add(a);
            tipos.put(titulo, esCurso ? "Curso" : "Evaluación");
        }
        return grupos.entrySet().stream()
                .map(e -> {
                    long hechas = contar(e.getValue(), Asignacion.Estado.completado);
                    return new AvanceCapacitacion(e.getKey(), tipos.get(e.getKey()),
                            e.getValue().size(), hechas, porcentaje(hechas, e.getValue().size()));
                })
                .sorted(Comparator.comparingInt(AvanceCapacitacion::porcentaje)
                        .thenComparing(AvanceCapacitacion::titulo))
                .toList();
    }

    private List<ActividadDia> actividad(List<IntentoEvaluacion> intentos, List<LeccionCompletada> lecciones) {
        LocalDate hoy = LocalDate.now();
        LocalDate desde = hoy.minusDays(DIAS_ACTIVIDAD - 1L);

        Map<LocalDate, Long> porDia = new HashMap<>();
        intentos.stream().map(IntentoEvaluacion::getFecha)
                .filter(f -> f != null).map(LocalDateTime::toLocalDate)
                .forEach(d -> porDia.merge(d, 1L, Long::sum));
        lecciones.stream().map(LeccionCompletada::getFecha)
                .filter(f -> f != null).map(LocalDateTime::toLocalDate)
                .forEach(d -> porDia.merge(d, 1L, Long::sum));

        long maximo = 0;
        for (int i = 0; i < DIAS_ACTIVIDAD; i++) {
            maximo = Math.max(maximo, porDia.getOrDefault(desde.plusDays(i), 0L));
        }
        List<ActividadDia> dias = new ArrayList<>();
        for (int i = 0; i < DIAS_ACTIVIDAD; i++) {
            LocalDate dia = desde.plusDays(i);
            long n = porDia.getOrDefault(dia, 0L);
            dias.add(new ActividadDia(dia, n, maximo == 0 ? 0 : (int) Math.round(n * 100.0 / maximo)));
        }
        return dias;
    }

    // ---------- Registro de eventos ----------

    private List<Evento> eventos(
            List<Asignacion> asignaciones,
            List<IntentoEvaluacion> intentos,
            List<LeccionCompletada> lecciones,
            Map<Integer, Usuario> estudiantes,
            Map<Integer, String> titulosEvaluacion,
            Map<Integer, String> titulosLeccion) {

        List<Evento> eventos = new ArrayList<>();

        for (IntentoEvaluacion i : intentos) {
            boolean aprobo = Boolean.TRUE.equals(i.getAprobado());
            eventos.add(new Evento(i.getFecha(), aprobo ? "ok" : "warn",
                    nombre(estudiantes.get(i.getUsuarioId())),
                    (aprobo ? "Aprobó " : "Reprobó ")
                            + titulosEvaluacion.getOrDefault(i.getEvaluacionId(), "una evaluación")
                            + " con " + i.getPuntaje() + " %"));
        }
        for (LeccionCompletada l : lecciones) {
            eventos.add(new Evento(l.getFecha(), "info",
                    nombre(estudiantes.get(l.getUsuarioId())),
                    "Completó la lección «"
                            + titulosLeccion.getOrDefault(l.getLeccionId(), "sin título") + "»"));
        }
        for (Asignacion a : asignaciones) {
            if (a.getFechaAsignacion() == null) {
                continue;
            }
            String titulo = a.getTipo() == Asignacion.Tipo.curso
                    ? (a.getCurso() == null ? "un curso" : a.getCurso().getTitulo())
                    : (a.getEvaluacion() == null ? "una evaluación" : a.getEvaluacion().getTitulo());
            eventos.add(new Evento(a.getFechaAsignacion(), "info",
                    nombre(a.getUsuario()), "Recibió la asignación: " + titulo));
        }

        return eventos.stream()
                .filter(e -> e.fecha() != null)
                .sorted(Comparator.comparing(Evento::fecha).reversed())
                .limit(MAX_EVENTOS)
                .toList();
    }

    private Map<Integer, String> titulosDeLecciones() {
        Map<Integer, String> titulos = new HashMap<>();
        for (Modulo m : moduloRepository.findAll()) {
            for (Leccion l : m.getLecciones()) {
                titulos.put(l.getId(), l.getTitulo());
            }
        }
        return titulos;
    }

    // ---------- Utilidades ----------

    private static String nombre(Usuario u) {
        return u == null ? "Estudiante" : u.getNombres() + " " + u.getApellidos();
    }

    private static long contar(List<Asignacion> lista, Asignacion.Estado estado) {
        return lista.stream().filter(a -> a.getEstado() == estado).count();
    }

    private static long contarNivel(List<EstudianteRiesgo> filas, String nivel) {
        return filas.stream().filter(f -> nivel.equals(f.nivel())).count();
    }

    static int porcentaje(long parte, long total) {
        return total == 0 ? 0 : (int) Math.round(parte * 100.0 / total);
    }

    private static boolean esPosterior(IntentoEvaluacion a, IntentoEvaluacion b) {
        if (a.getFecha() == null || b.getFecha() == null) {
            return a.getId() > b.getId();
        }
        int c = a.getFecha().compareTo(b.getFecha());
        return c != 0 ? c > 0 : a.getId() > b.getId();
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
