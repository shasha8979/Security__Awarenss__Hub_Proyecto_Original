package com.sah.service;

import com.sah.dto.BloqueContenido;
import com.sah.dto.CuestionarioDTO;
import com.sah.dto.LeccionVistaDTO;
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

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ruta de aprendizaje del estudiante: módulos, lecciones y evaluación
 * final de un curso asignado.
 *
 * Reglas:
 * - Solo el estudiante dueño de la asignación la recorre; las ajenas
 *   responden "no existe" para no revelar qué ids hay.
 * - Las lecciones se desbloquean en orden: para abrir una hay que haber
 *   terminado todas las anteriores (de todos los módulos previos).
 * - Al terminar la primera lección la asignación pasa a "progreso".
 * - La evaluación final se habilita al terminar todas las lecciones.
 *   Cada envío se guarda como intento; la asignación queda "completado"
 *   solo si la nota alcanza el porcentaje de aprobación.
 * - Un curso con lecciones y sin evaluación se completa al terminar la
 *   última lección.
 */
@Service
@Transactional(readOnly = true)
public class RutaAprendizajeService {

    private final AsignacionRepository asignacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final ModuloRepository moduloRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final PreguntaRepository preguntaRepository;
    private final LeccionCompletadaRepository leccionCompletadaRepository;
    private final IntentoEvaluacionRepository intentoRepository;

    public RutaAprendizajeService(
            AsignacionRepository asignacionRepository,
            UsuarioRepository usuarioRepository,
            ModuloRepository moduloRepository,
            EvaluacionRepository evaluacionRepository,
            PreguntaRepository preguntaRepository,
            LeccionCompletadaRepository leccionCompletadaRepository,
            IntentoEvaluacionRepository intentoRepository) {

        this.asignacionRepository = asignacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.moduloRepository = moduloRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.preguntaRepository = preguntaRepository;
        this.leccionCompletadaRepository = leccionCompletadaRepository;
        this.intentoRepository = intentoRepository;
    }

    // ---------- Consultas ----------

    public RutaCursoDTO verRuta(Integer asignacionId, String correo) {

        Contexto ctx = cargar(asignacionId, correo);

        int primeraPendiente = ctx.primeraPendiente();
        List<RutaCursoDTO.ModuloDTO> modulos = new ArrayList<>();
        int indice = 0;

        for (Modulo modulo : ctx.modulos) {

            List<RutaCursoDTO.LeccionDTO> lecciones = new ArrayList<>();
            int completadas = 0;

            for (Leccion leccion : modulo.getLecciones()) {
                String estado;
                if (ctx.completadas.contains(leccion.getId())) {
                    estado = "completada";
                    completadas++;
                } else if (indice <= primeraPendiente) {
                    estado = "disponible";
                } else {
                    estado = "bloqueada";
                }
                lecciones.add(new RutaCursoDTO.LeccionDTO(
                        leccion.getId(), leccion.getOrden(), leccion.getTitulo(),
                        leccion.getMinutos(), estado));
                indice++;
            }

            String estadoModulo = completadas == lecciones.size()
                    ? "completado"
                    : lecciones.stream().anyMatch(l -> !l.estado().equals("bloqueada"))
                            ? "actual" : "bloqueado";

            modulos.add(new RutaCursoDTO.ModuloDTO(
                    modulo.getId(), modulo.getOrden(), modulo.getTitulo(),
                    modulo.getDescripcion(), estadoModulo, completadas, lecciones));
        }

        Integer siguiente = primeraPendiente < ctx.lecciones.size()
                ? ctx.lecciones.get(primeraPendiente).getId()
                : null;

        return new RutaCursoDTO(
                ctx.asignacion.getId(),
                ctx.asignacion.getTipo().name(),
                ctx.titulo(),
                ctx.descripcion(),
                ctx.curso() == null ? null : ctx.curso().getDuracion(),
                ctx.asignacion.getEstado().name(),
                modulos,
                ctx.lecciones.size(),
                ctx.completadas.size(),
                siguiente,
                resumenEvaluacion(ctx));
    }

    public LeccionVistaDTO verLeccion(Integer asignacionId, Integer leccionId, String correo) {

        Contexto ctx = cargar(asignacionId, correo);
        int indice = indiceDisponible(ctx, leccionId);
        Leccion leccion = ctx.lecciones.get(indice);

        return new LeccionVistaDTO(
                ctx.asignacion.getId(),
                ctx.titulo(),
                leccion.getModulo().getOrden(),
                leccion.getModulo().getTitulo(),
                leccion.getId(),
                leccion.getTitulo(),
                leccion.getMinutos(),
                BloqueContenido.desde(leccion.getContenido()),
                ctx.completadas.contains(leccion.getId()),
                indice > 0 ? ctx.lecciones.get(indice - 1).getId() : null,
                indice + 1 < ctx.lecciones.size() ? ctx.lecciones.get(indice + 1).getId() : null,
                indice + 1,
                ctx.lecciones.size());
    }

    public CuestionarioDTO verCuestionario(Integer asignacionId, String correo) {

        Contexto ctx = cargar(asignacionId, correo);
        validarEvaluacionHabilitada(ctx);

        List<CuestionarioDTO.PreguntaDTO> preguntas = preguntas(ctx.evaluacion).stream()
                .map(p -> new CuestionarioDTO.PreguntaDTO(
                        p.getId(), p.getOrden(), p.getEnunciado(),
                        p.getOpciones().stream()
                                .map(o -> new CuestionarioDTO.OpcionDTO(o.getId(), o.getTexto()))
                                .toList()))
                .toList();

        return new CuestionarioDTO(
                ctx.asignacion.getId(),
                ctx.evaluacion.getId(),
                ctx.evaluacion.getTitulo(),
                ctx.evaluacion.getDescripcion(),
                ctx.evaluacion.getPorcentajeAprobacion(),
                intentos(ctx).size(),
                preguntas);
    }

    // ---------- Acciones ----------

    /**
     * Marca una lección como terminada.
     *
     * @return id de la siguiente lección de la ruta, o null si era la última
     */
    @Transactional
    public Integer completarLeccion(Integer asignacionId, Integer leccionId, String correo) {

        Contexto ctx = cargar(asignacionId, correo);
        int indice = indiceDisponible(ctx, leccionId);

        if (ctx.completadas.add(leccionId)) {
            leccionCompletadaRepository.save(
                    new LeccionCompletada(ctx.usuario.getId(), leccionId));
        }

        Asignacion asignacion = ctx.asignacion;

        if (asignacion.getEstado() == Asignacion.Estado.pendiente) {
            asignacion.setEstado(Asignacion.Estado.progreso);
        }

        // Sin evaluación final, terminar la última lección completa el curso
        if (ctx.evaluacion == null && ctx.completadas.size() == ctx.lecciones.size()) {
            asignacion.setEstado(Asignacion.Estado.completado);
        }

        asignacionRepository.save(asignacion);

        return indice + 1 < ctx.lecciones.size()
                ? ctx.lecciones.get(indice + 1).getId()
                : null;
    }

    /**
     * Califica un envío de la evaluación final.
     *
     * @param respuestas id de pregunta -> id de la opción elegida
     */
    @Transactional
    public ResultadoEvaluacionDTO calificar(
            Integer asignacionId, Map<Integer, Integer> respuestas, String correo) {

        Contexto ctx = cargar(asignacionId, correo);
        validarEvaluacionHabilitada(ctx);

        List<Pregunta> preguntas = preguntas(ctx.evaluacion);

        long sinResponder = preguntas.stream()
                .filter(p -> respuestas.get(p.getId()) == null)
                .count();

        if (sinResponder > 0) {
            throw new IllegalArgumentException(sinResponder == 1
                    ? "Falta responder 1 pregunta."
                    : "Faltan responder " + sinResponder + " preguntas.");
        }

        List<Opcion> elegidas = new ArrayList<>();
        for (Pregunta pregunta : preguntas) {
            Integer opcionId = respuestas.get(pregunta.getId());
            elegidas.add(pregunta.getOpciones().stream()
                    .filter(o -> o.getId().equals(opcionId))
                    .findFirst()
                    // Opción de otra pregunta o inventada: dato manipulado
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Una de las respuestas no es válida. Vuelve a cargar la evaluación.")));
        }

        int correctas = (int) elegidas.stream().filter(o -> Boolean.TRUE.equals(o.getEsCorrecta())).count();
        int total = preguntas.size();
        int puntaje = correctas * 100 / total;
        boolean aprobado = puntaje >= ctx.evaluacion.getPorcentajeAprobacion();

        intentoRepository.save(new IntentoEvaluacion(
                ctx.usuario.getId(), ctx.evaluacion.getId(), correctas, total, puntaje, aprobado));

        Asignacion asignacion = ctx.asignacion;
        asignacion.setEstado(aprobado ? Asignacion.Estado.completado : Asignacion.Estado.progreso);
        asignacionRepository.save(asignacion);

        List<ResultadoEvaluacionDTO.RevisionDTO> revision = new ArrayList<>();
        for (int i = 0; i < preguntas.size(); i++) {
            Pregunta pregunta = preguntas.get(i);
            Opcion elegida = elegidas.get(i);
            String textoCorrecto = aprobado
                    ? pregunta.getOpciones().stream()
                            .filter(o -> Boolean.TRUE.equals(o.getEsCorrecta()))
                            .map(Opcion::getTexto)
                            .findFirst().orElse(null)
                    : null;

            revision.add(new ResultadoEvaluacionDTO.RevisionDTO(
                    pregunta.getOrden(), pregunta.getEnunciado(), elegida.getTexto(),
                    Boolean.TRUE.equals(elegida.getEsCorrecta()), textoCorrecto));
        }

        return new ResultadoEvaluacionDTO(
                asignacion.getId(), ctx.evaluacion.getTitulo(), correctas, total,
                puntaje, ctx.evaluacion.getPorcentajeAprobacion(), aprobado, revision);
    }

    /**
     * true si la asignación tiene ruta de aprendizaje (lecciones o una
     * evaluación con preguntas). En ese caso solo se completa recorriéndola,
     * no con el botón manual "Completar".
     */
    public boolean tieneRuta(Asignacion asignacion) {
        if (asignacion.getTipo() == Asignacion.Tipo.evaluacion) {
            return asignacion.getEvaluacion() != null
                    && preguntaRepository.existsByEvaluacionId(asignacion.getEvaluacion().getId());
        }
        Curso curso = asignacion.getCurso();
        return curso != null
                && (!moduloRepository.findByCursoIdOrderByOrdenAsc(curso.getId()).isEmpty()
                    || evaluacionFinal(curso.getId()) != null);
    }

    // ---------- Apoyo ----------

    private Contexto cargar(Integer asignacionId, String correo) {

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new AccesoDenegadoException("No hay una sesión válida."));

        if (!"empleado".equalsIgnoreCase(usuario.getRol())) {
            throw new AccesoDenegadoException("Solo los estudiantes recorren las rutas de aprendizaje.");
        }

        Asignacion asignacion = asignacionRepository.findById(asignacionId)
                .filter(a -> a.getUsuario().getId().equals(usuario.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No tienes una capacitación con id " + asignacionId + "."));

        List<Modulo> modulos;
        Evaluacion evaluacion;

        if (asignacion.getTipo() == Asignacion.Tipo.curso) {
            modulos = moduloRepository.findByCursoIdOrderByOrdenAsc(asignacion.getCurso().getId());
            evaluacion = evaluacionFinal(asignacion.getCurso().getId());
        } else {
            modulos = List.of();
            evaluacion = asignacion.getEvaluacion() != null
                    && preguntaRepository.existsByEvaluacionId(asignacion.getEvaluacion().getId())
                    ? asignacion.getEvaluacion() : null;
        }

        List<Leccion> lecciones = modulos.stream()
                .flatMap(m -> m.getLecciones().stream())
                .toList();

        Set<Integer> completadas = lecciones.isEmpty()
                ? new java.util.HashSet<>()
                : new java.util.HashSet<>(leccionCompletadaRepository.idsCompletadas(
                        usuario.getId(), lecciones.stream().map(Leccion::getId).toList()));

        return new Contexto(usuario, asignacion, modulos, lecciones, completadas, evaluacion);
    }

    /** Primera evaluación activa del curso que tenga preguntas. */
    private Evaluacion evaluacionFinal(Integer cursoId) {
        return evaluacionRepository.findByCursoIdOrderByIdAsc(cursoId).stream()
                .filter(e -> e.getEstado() == Evaluacion.EstadoEvaluacion.activo)
                .filter(e -> preguntaRepository.existsByEvaluacionId(e.getId()))
                .findFirst()
                .orElse(null);
    }

    /** Índice de la lección en la ruta; falla si no es de la ruta o está bloqueada. */
    private int indiceDisponible(Contexto ctx, Integer leccionId) {

        int indice = -1;
        for (int i = 0; i < ctx.lecciones.size(); i++) {
            if (ctx.lecciones.get(i).getId().equals(leccionId)) {
                indice = i;
                break;
            }
        }

        if (indice < 0) {
            throw new RecursoNoEncontradoException("Esa lección no pertenece a esta capacitación.");
        }

        if (indice > ctx.primeraPendiente()) {
            throw new IllegalArgumentException(
                    "Primero termina las lecciones anteriores para desbloquear esta.");
        }
        return indice;
    }

    private void validarEvaluacionHabilitada(Contexto ctx) {
        if (ctx.evaluacion == null) {
            throw new IllegalArgumentException("Esta capacitación no tiene evaluación.");
        }
        if (ctx.completadas.size() < ctx.lecciones.size()) {
            throw new IllegalArgumentException(
                    "Termina todas las lecciones para habilitar la evaluación final.");
        }
        if (ctx.asignacion.getEstado() == Asignacion.Estado.completado) {
            throw new IllegalArgumentException("Ya aprobaste esta evaluación.");
        }
    }

    private RutaCursoDTO.EvaluacionDTO resumenEvaluacion(Contexto ctx) {

        if (ctx.evaluacion == null) {
            return null;
        }

        List<IntentoEvaluacion> intentos = intentos(ctx);

        return new RutaCursoDTO.EvaluacionDTO(
                ctx.evaluacion.getId(),
                ctx.evaluacion.getTitulo(),
                ctx.evaluacion.getDescripcion(),
                ctx.evaluacion.getPorcentajeAprobacion(),
                preguntas(ctx.evaluacion).size(),
                ctx.completadas.size() == ctx.lecciones.size(),
                intentos.stream().anyMatch(i -> Boolean.TRUE.equals(i.getAprobado())),
                intentos.stream().map(IntentoEvaluacion::getPuntaje)
                        .filter(Objects::nonNull).max(Integer::compare).orElse(null),
                intentos.size());
    }

    private List<IntentoEvaluacion> intentos(Contexto ctx) {
        return intentoRepository.findByUsuarioIdAndEvaluacionIdOrderByFechaDescIdDesc(
                ctx.usuario.getId(), ctx.evaluacion.getId());
    }

    private List<Pregunta> preguntas(Evaluacion evaluacion) {
        return preguntaRepository.findByEvaluacionIdOrderByOrdenAsc(evaluacion.getId());
    }

    /** Datos cargados de una asignación para aplicar las reglas. */
    private record Contexto(
            Usuario usuario,
            Asignacion asignacion,
            List<Modulo> modulos,
            List<Leccion> lecciones,
            Set<Integer> completadas,
            Evaluacion evaluacion) {

        /** Índice de la primera lección sin terminar (= tamaño si no queda ninguna). */
        int primeraPendiente() {
            for (int i = 0; i < lecciones.size(); i++) {
                if (!completadas.contains(lecciones.get(i).getId())) {
                    return i;
                }
            }
            return lecciones.size();
        }

        Curso curso() {
            return asignacion.getTipo() == Asignacion.Tipo.curso ? asignacion.getCurso() : null;
        }

        String titulo() {
            return curso() != null ? curso().getTitulo() : asignacion.getEvaluacion().getTitulo();
        }

        String descripcion() {
            return curso() != null ? curso().getDescripcion() : asignacion.getEvaluacion().getDescripcion();
        }
    }
}
