package com.sah.service;

import com.sah.dto.DetalleEstudianteDTO;
import com.sah.dto.DetalleEstudianteDTO.Capacitacion;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Asignacion;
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

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Detalle del progreso de un estudiante para el administrador de su
 * empresa: lecciones vistas de cada curso y notas de cada evaluación.
 *
 * La empresa sale de la sesión del administrador, nunca de la URL: un
 * estudiante de otra empresa responde "no existe" (no revela ids).
 */
@Service
@Transactional(readOnly = true)
public class DetalleEstudianteService {

    private final UsuarioRepository usuarioRepository;
    private final AsignacionRepository asignacionRepository;
    private final ModuloRepository moduloRepository;
    private final LeccionCompletadaRepository leccionCompletadaRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final PreguntaRepository preguntaRepository;
    private final IntentoEvaluacionRepository intentoRepository;

    public DetalleEstudianteService(
            UsuarioRepository usuarioRepository,
            AsignacionRepository asignacionRepository,
            ModuloRepository moduloRepository,
            LeccionCompletadaRepository leccionCompletadaRepository,
            EvaluacionRepository evaluacionRepository,
            PreguntaRepository preguntaRepository,
            IntentoEvaluacionRepository intentoRepository) {

        this.usuarioRepository = usuarioRepository;
        this.asignacionRepository = asignacionRepository;
        this.moduloRepository = moduloRepository;
        this.leccionCompletadaRepository = leccionCompletadaRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.preguntaRepository = preguntaRepository;
        this.intentoRepository = intentoRepository;
    }

    /**
     * @param estudianteId    id del estudiante (viene de la URL)
     * @param empresaIdSesion empresa del administrador que inició sesión
     * @throws RecursoNoEncontradoException si no es un estudiante de esa empresa
     */
    public DetalleEstudianteDTO detalle(Integer estudianteId, Integer empresaIdSesion) {

        Usuario estudiante = usuarioRepository.findById(estudianteId)
                .filter(u -> "empleado".equals(u.getRol()))
                .filter(u -> empresaIdSesion != null
                        && u.getEmpresa() != null
                        && empresaIdSesion.equals(u.getEmpresa().getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Ese estudiante no pertenece a tu empresa."));

        List<Capacitacion> capacitaciones = asignacionRepository.findByUsuario_Id(estudiante.getId())
                .stream()
                .sorted(Comparator.comparing(Asignacion::getFechaAsignacion,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(asignacion -> capacitacion(estudiante.getId(), asignacion))
                .toList();

        return new DetalleEstudianteDTO(
                estudiante.getId(),
                estudiante.getNombres() + " " + estudiante.getApellidos(),
                estudiante.getCorreo(),
                "activo".equals(estudiante.getEstado()) ? "Activo" : "Inactivo",
                capacitaciones);
    }

    private Capacitacion capacitacion(Integer usuarioId, Asignacion asignacion) {

        boolean esCurso = asignacion.getTipo() == Asignacion.Tipo.curso;
        int leccionesTotal = 0;
        int leccionesCompletadas = 0;
        Evaluacion evaluacion;

        if (esCurso) {
            List<Integer> lecciones = moduloRepository
                    .findByCursoIdOrderByOrdenAsc(asignacion.getCurso().getId()).stream()
                    .map(Modulo::getLecciones)
                    .flatMap(List::stream)
                    .map(Leccion::getId)
                    .toList();
            leccionesTotal = lecciones.size();
            leccionesCompletadas = lecciones.isEmpty() ? 0
                    : leccionCompletadaRepository.idsCompletadas(usuarioId, lecciones).size();
            // La misma evaluación final que usa la ruta de aprendizaje
            evaluacion = evaluacionRepository.findByCursoIdOrderByIdAsc(asignacion.getCurso().getId())
                    .stream()
                    .filter(e -> e.getEstado() == Evaluacion.EstadoEvaluacion.activo)
                    .filter(e -> preguntaRepository.existsByEvaluacionId(e.getId()))
                    .findFirst()
                    .orElse(null);
        } else {
            evaluacion = asignacion.getEvaluacion();
        }

        List<IntentoEvaluacion> intentos = evaluacion == null ? List.of()
                : intentoRepository.findByUsuarioIdAndEvaluacionIdOrderByFechaDescIdDesc(
                        usuarioId, evaluacion.getId());

        Integer mejor = intentos.stream().map(IntentoEvaluacion::getPuntaje)
                .filter(Objects::nonNull).max(Integer::compare).orElse(null);

        return new Capacitacion(
                asignacion.getTipo().name(),
                esCurso ? asignacion.getCurso().getTitulo() : asignacion.getEvaluacion().getTitulo(),
                asignacion.getEstado().name(),
                asignacion.getFechaAsignacion(),
                leccionesTotal,
                leccionesCompletadas,
                evaluacion == null ? null : evaluacion.getTitulo(),
                evaluacion == null ? null : evaluacion.getPorcentajeAprobacion(),
                intentos.size(),
                mejor,
                intentos.isEmpty() ? null : intentos.get(0).getPuntaje(),
                intentos.isEmpty() ? null
                        : intentos.stream().anyMatch(i -> Boolean.TRUE.equals(i.getAprobado())),
                intentos.isEmpty() ? null : intentos.get(0).getFecha());
    }
}
