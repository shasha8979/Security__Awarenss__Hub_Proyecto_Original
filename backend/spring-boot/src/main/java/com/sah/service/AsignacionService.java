
package com.sah.service;

import com.sah.dto.CursoAsignableDTO;
import com.sah.dto.ResultadoAsignacionMultipleDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Asignacion;
import com.sah.model.Usuario;
import com.sah.model.Curso;
import com.sah.model.Evaluacion;

import com.sah.repository.AsignacionRepository;
import com.sah.repository.UsuarioRepository;
import com.sah.repository.CursoRepository;
import com.sah.repository.EvaluacionRepository;
import com.sah.notificacion.AsignacionCreadaEvento;

import org.springframework.context.ApplicationEventPublisher;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AsignacionService {

    private final AsignacionRepository asignacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final CursoRepository cursoRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final ApplicationEventPublisher eventos;
    private final RutaAprendizajeService rutaAprendizajeService;

    public AsignacionService(
            AsignacionRepository asignacionRepository,
            UsuarioRepository usuarioRepository,
            CursoRepository cursoRepository,
            EvaluacionRepository evaluacionRepository,
            ApplicationEventPublisher eventos,
            RutaAprendizajeService rutaAprendizajeService) {

        this.asignacionRepository = asignacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.cursoRepository = cursoRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.eventos = eventos;
        this.rutaAprendizajeService = rutaAprendizajeService;
    }

    // CONSULTAR ASIGNACIONES SEGUN EL ROL

    public List<Asignacion> listarAsignaciones() {

        Usuario actual = obtenerUsuarioActual();
        String rol = actual.getRol();

        if ("admin".equalsIgnoreCase(rol)) {
            return asignacionRepository.findAll();
        }

        if ("admin_empresa".equalsIgnoreCase(rol)) {

            if (actual.getEmpresa() == null) {
                throw new IllegalStateException(
                        "Tu cuenta no tiene una empresa asignada."
                );
            }

            return asignacionRepository.findByUsuario_Empresa_Id(
                    actual.getEmpresa().getId()
            );
        }

        if ("empleado".equalsIgnoreCase(rol)) {
            return asignacionRepository.findByUsuario_Id(actual.getId());
        }

        throw new IllegalStateException(
                "Rol de usuario no autorizado."
        );
    }

    // CREAR ASIGNACION

    @Transactional
    public Asignacion crearAsignacion(
            Integer usuarioId,
            Integer cursoId,
            Integer evaluacionId,
            Asignacion.Tipo tipo) {

        Usuario actual = obtenerUsuarioActual();

        // Validar el rol del usuario que realiza la operación.

        String rol = actual.getRol();

        if (!"admin".equalsIgnoreCase(rol)
                && !"admin_empresa".equalsIgnoreCase(rol)) {

            throw new IllegalStateException(
                    "No tienes permisos para crear asignaciones."
            );
        }

        // Validar el tipo de asignación.

        if (tipo == null) {
            throw new IllegalArgumentException(
                    "Debes seleccionar un tipo de asignación."
            );
        }

        if (tipo == Asignacion.Tipo.curso
                && (cursoId == null || evaluacionId != null)) {

            throw new IllegalArgumentException(
                    "Para asignar un curso debes seleccionar únicamente un curso."
            );
        }

        if (tipo == Asignacion.Tipo.evaluacion
                && (evaluacionId == null || cursoId != null)) {

            throw new IllegalArgumentException(
                    "Para asignar una evaluación debes seleccionar únicamente una evaluación."
            );
        }

        // Buscar al empleado.

        Usuario empleado = usuarioRepository.findById(usuarioId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "El empleado seleccionado no existe."
                        )
                );

        if (!"empleado".equalsIgnoreCase(empleado.getRol())) {
            throw new IllegalArgumentException(
                    "Las asignaciones solo pueden realizarse a empleados."
            );
        }

        if (!"activo".equalsIgnoreCase(empleado.getEstado())) {
            throw new IllegalArgumentException(
                    "No puedes asignar contenido a un empleado inactivo."
            );
        }

        // Validar que el administrador de empresa
        // solo asigne a empleados de su propia empresa.

        if ("admin_empresa".equalsIgnoreCase(rol)) {

            if (actual.getEmpresa() == null
                    || empleado.getEmpresa() == null
                    || !actual.getEmpresa().getId().equals(
                            empleado.getEmpresa().getId())) {

                throw new IllegalStateException(
                        "No puedes asignar contenido a empleados de otra empresa."
                );
            }
        }

        Asignacion asignacion = new Asignacion();

        asignacion.setUsuario(empleado);
        asignacion.setEstado(Asignacion.Estado.pendiente);
        asignacion.setTipo(tipo);

        // ASIGNACION DE CURSO

        if (tipo == Asignacion.Tipo.curso) {

            Curso curso = cursoRepository.findById(cursoId)
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "El curso seleccionado no existe."
                            )
                    );

            if (curso.getEstado() != Curso.EstadoCurso.activo) {
                throw new IllegalArgumentException(
                        "No puedes asignar un curso inactivo."
                );
            }

            if (asignacionRepository
                    .existsByUsuario_IdAndCurso_Id(usuarioId, cursoId)) {

                throw new IllegalStateException(
                        "Este empleado ya tiene asignado ese curso."
                );
            }

            asignacion.setCurso(curso);
            asignacion.setEvaluacion(null);
        }

        // ASIGNACION DE EVALUACION

        if (tipo == Asignacion.Tipo.evaluacion) {

            Evaluacion evaluacion =
                    evaluacionRepository.findById(evaluacionId)
                            .orElseThrow(() ->
                                    new IllegalArgumentException(
                                            "La evaluación seleccionada no existe."
                                    )
                            );

            if (evaluacion.getEstado()
                    != Evaluacion.EstadoEvaluacion.activo) {

                throw new IllegalArgumentException(
                        "No puedes asignar una evaluación inactiva."
                );
            }

            if (asignacionRepository
                    .existsByUsuario_IdAndEvaluacion_Id(
                            usuarioId,
                            evaluacionId)) {

                throw new IllegalStateException(
                        "Este empleado ya tiene asignada esa evaluación."
                );
            }

            evaluacionRepository.findById(evaluacion.getId())
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "La evaluación no existe."
                            )
                    );

            Curso cursoRelacionado = cursoRepository
                    .findById(evaluacion.getCursoId())
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "El curso asociado a la evaluación no existe."
                            )
                    );

            if (cursoRelacionado.getEstado()
                    != Curso.EstadoCurso.activo) {

                throw new IllegalArgumentException(
                        "No puedes asignar evaluaciones de cursos inactivos."
                );
            }

            asignacion.setEvaluacion(evaluacion);
            asignacion.setCurso(null);
        }

        Asignacion guardada = asignacionRepository.save(asignacion);

        // Aviso por correo al estudiante (se envia despues del commit)
        eventos.publishEvent(new AsignacionCreadaEvento(
                empleado.getCorreo(),
                empleado.getNombres(),
                tipo == Asignacion.Tipo.curso ? "el curso" : "la evaluación",
                tipo == Asignacion.Tipo.curso
                        ? guardada.getCurso().getTitulo()
                        : guardada.getEvaluacion().getTitulo()
        ));

        return guardada;
    }

    // ASIGNAR VARIOS CURSOS A LA VEZ (pagina web)

    /**
     * Asigna al estudiante todos los cursos elegidos en una sola operación.
     * Cada curso lleva su propia evaluación final dentro de la ruta de
     * aprendizaje, así que no se elige una evaluación aparte y no es posible
     * combinar un curso con la evaluación de otro.
     *
     * Los cursos que el estudiante ya tiene se omiten (no se duplican).
     * Si un curso no es válido (no existe o está inactivo) no se guarda
     * ninguno: la transacción se revierte completa.
     */
    @Transactional
    public ResultadoAsignacionMultipleDTO asignarCursos(Integer usuarioId, List<Integer> cursoIds) {

        if (usuarioId == null) {
            throw new IllegalArgumentException("Selecciona el estudiante.");
        }

        List<Integer> elegidos = cursoIds == null ? List.of()
                : cursoIds.stream().filter(java.util.Objects::nonNull).distinct().toList();

        if (elegidos.isEmpty()) {
            throw new IllegalArgumentException("Selecciona al menos un curso.");
        }

        List<String> asignados = new java.util.ArrayList<>();
        List<String> omitidos = new java.util.ArrayList<>();

        for (Integer cursoId : elegidos) {
            if (asignacionRepository.existsByUsuario_IdAndCurso_Id(usuarioId, cursoId)) {
                omitidos.add(cursoRepository.findById(cursoId)
                        .map(Curso::getTitulo).orElse("Curso " + cursoId));
                continue;
            }
            Asignacion creada = crearAsignacion(usuarioId, cursoId, null, Asignacion.Tipo.curso);
            asignados.add(creada.getCurso().getTitulo());
        }

        return new ResultadoAsignacionMultipleDTO(asignados, omitidos);
    }

    /** Cursos activos con el título de su evaluación final, para el formulario. */
    public List<CursoAsignableDTO> cursosAsignablesConEvaluacion() {

        java.util.Map<Integer, String> evaluacionPorCurso = new java.util.HashMap<>();
        evaluacionRepository.findAll().stream()
                .filter(e -> e.getEstado() == Evaluacion.EstadoEvaluacion.activo)
                .sorted(java.util.Comparator.comparing(Evaluacion::getId))
                .forEach(e -> evaluacionPorCurso.putIfAbsent(e.getCursoId(), e.getTitulo()));

        return cursosAsignables().stream()
                .map(c -> new CursoAsignableDTO(
                        c.getId(),
                        c.getTitulo(),
                        c.getNivelDificultad() == null ? null : c.getNivelDificultad().name(),
                        c.getDuracion(),
                        evaluacionPorCurso.get(c.getId())))
                .toList();
    }

    // FILTRAR ASIGNACIONES (pagina web)

    /** Asignaciones visibles para el rol actual, filtradas por estado y tipo (null = todos). */
    public List<Asignacion> listarAsignaciones(Asignacion.Estado estado, Asignacion.Tipo tipo) {
        return listarAsignaciones().stream()
                .filter(a -> estado == null || a.getEstado() == estado)
                .filter(a -> tipo == null || a.getTipo() == tipo)
                .sorted(java.util.Comparator.comparing(Asignacion::getId).reversed())
                .toList();
    }

    // OPCIONES DEL FORMULARIO DE ASIGNACION

    /**
     * Estudiantes activos a los que el usuario actual puede asignar:
     * todos (admin) o solo los de su empresa (admin_empresa).
     */
    public List<Usuario> estudiantesAsignables() {

        Usuario actual = obtenerUsuarioActual();

        List<Usuario> candidatos;

        if ("admin_empresa".equalsIgnoreCase(actual.getRol())) {
            if (actual.getEmpresa() == null) {
                return List.of();
            }
            candidatos = usuarioRepository.findByEmpresa_IdAndRol(
                    actual.getEmpresa().getId(), "empleado");
        } else {
            candidatos = usuarioRepository.findByRol("empleado");
        }

        return candidatos.stream()
                .filter(u -> "activo".equalsIgnoreCase(u.getEstado()))
                .sorted(java.util.Comparator.comparing(Usuario::getNombres))
                .toList();
    }

    /** Cursos activos que se pueden asignar. */
    public List<Curso> cursosAsignables() {
        return cursoRepository.findAll().stream()
                .filter(c -> c.getEstado() == Curso.EstadoCurso.activo)
                .toList();
    }

    /** Evaluaciones activas que se pueden asignar. */
    public List<Evaluacion> evaluacionesAsignables() {
        return evaluacionRepository.findAll().stream()
                .filter(e -> e.getEstado() == Evaluacion.EstadoEvaluacion.activo)
                .toList();
    }

    // REGISTRAR AVANCE DEL ESTUDIANTE

    /**
     * El estudiante registra su avance en una asignación propia.
     *
     * Reglas:
     * - Solo el rol empleado (estudiante) registra avance.
     * - Solo sobre sus asignaciones; las de otros responden "no existe"
     *   para no revelar qué ids hay.
     * - El estado avanza de uno en uno: pendiente -> progreso -> completado.
     *   No se puede retroceder ni modificar una capacitación completada.
     * - Si la capacitación tiene ruta de aprendizaje (lecciones o evaluación),
     *   solo se completa recorriéndola (RutaAprendizajeService), no a mano.
     */
    @Transactional
    public Asignacion registrarAvance(Integer asignacionId, Asignacion.Estado nuevoEstado) {

        if (nuevoEstado == null) {
            throw new IllegalArgumentException("Debes indicar el nuevo estado.");
        }

        Usuario actual = obtenerUsuarioActual();

        if (!"empleado".equalsIgnoreCase(actual.getRol())) {
            throw new AccesoDenegadoException(
                    "Solo los estudiantes registran su avance.");
        }

        Asignacion asignacion = asignacionRepository.findById(asignacionId)
                .filter(a -> a.getUsuario().getId().equals(actual.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No tienes una asignación con id " + asignacionId + "."));

        Asignacion.Estado estadoActual = asignacion.getEstado();

        if (estadoActual == Asignacion.Estado.completado) {
            throw new IllegalArgumentException("Esta capacitación ya está completada.");
        }

        if (nuevoEstado.ordinal() <= estadoActual.ordinal()) {
            throw new IllegalArgumentException("No puedes volver a un estado anterior.");
        }

        if (nuevoEstado.ordinal() > estadoActual.ordinal() + 1) {
            throw new IllegalArgumentException(
                    "Primero debes iniciar la capacitación.");
        }

        if (nuevoEstado == Asignacion.Estado.completado
                && rutaAprendizajeService.tieneRuta(asignacion)) {
            throw new IllegalArgumentException(
                    "Esta capacitación se completa terminando sus lecciones"
                            + " y aprobando la evaluación final.");
        }

        asignacion.setEstado(nuevoEstado);

        return asignacionRepository.save(asignacion);
    }

    // OBTENER USUARIO AUTENTICADO

    private Usuario obtenerUsuarioActual() {

        Authentication autenticacion =
                SecurityContextHolder.getContext().getAuthentication();

        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || "anonymousUser".equals(autenticacion.getName())) {

            throw new IllegalStateException(
                    "No hay una sesión autenticada."
            );
        }

        return usuarioRepository.findByCorreo(
                autenticacion.getName()
        ).orElseThrow(() ->
                new IllegalStateException(
                        "Usuario no encontrado."
                )
        );
    }
}
