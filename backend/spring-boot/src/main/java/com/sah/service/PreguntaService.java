package com.sah.service;

import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Evaluacion;
import com.sah.model.Opcion;
import com.sah.model.Pregunta;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.OpcionRepository;
import com.sah.repository.PreguntaRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Administración de las preguntas de una evaluación y de sus opciones
 * de respuesta (tablas preguntas y opciones de la migración 001).
 *
 * Reglas de cada pregunta (las mismas del backend PHP,
 * EvaluacionController::validarPreguntas, y de la calificación de
 * RutaAprendizajeService, que espera una sola opción elegida y correcta):
 *  - enunciado obligatorio;
 *  - al menos 2 opciones, ninguna vacía, máximo 255 caracteres cada una
 *    (opciones.texto es VARCHAR(255));
 *  - exactamente 1 opción correcta.
 *
 * Además, no se puede eliminar la única pregunta de una evaluación activa:
 * el estudiante quedaría con una evaluación sin preguntas.
 *
 * preguntas(evaluacion_id, orden) y opciones(pregunta_id, orden) tienen
 * índice único (migración 002). Por eso al reordenar se pasa primero por
 * valores negativos temporales y se escribe en la base en dos pasos.
 */
@Service
@Transactional
public class PreguntaService {

    public static final int MIN_OPCIONES = 2;
    public static final int MAX_TEXTO_OPCION = 255;
    public static final int MAX_ENUNCIADO = 5000;

    /** Una opción tal como llega del formulario. */
    public record OpcionDatos(String texto, boolean correcta) {
    }

    private final PreguntaRepository preguntaRepository;
    private final OpcionRepository opcionRepository;
    private final EvaluacionRepository evaluacionRepository;
    private final IntentoEvaluacionRepository intentoRepository;

    public PreguntaService(
            PreguntaRepository preguntaRepository,
            OpcionRepository opcionRepository,
            EvaluacionRepository evaluacionRepository,
            IntentoEvaluacionRepository intentoRepository) {
        this.preguntaRepository = preguntaRepository;
        this.opcionRepository = opcionRepository;
        this.evaluacionRepository = evaluacionRepository;
        this.intentoRepository = intentoRepository;
    }

    /** Preguntas de la evaluación en orden, con sus opciones cargadas. */
    @Transactional(readOnly = true)
    public List<Pregunta> listarPreguntas(Integer evaluacionId) {
        return preguntaRepository.findByEvaluacionIdOrderByOrdenAsc(evaluacionId);
    }

    /** Total de preguntas por id de evaluación (una sola consulta). */
    @Transactional(readOnly = true)
    public Map<Integer, Long> contarPreguntasPorEvaluacion() {
        Map<Integer, Long> totales = new HashMap<>();
        for (Object[] fila : preguntaRepository.contarPorEvaluacion()) {
            totales.put((Integer) fila[0], (Long) fila[1]);
        }
        return totales;
    }

    /** true si algún estudiante ya presentó la evaluación. */
    @Transactional(readOnly = true)
    public boolean tieneIntentos(Integer evaluacionId) {
        return intentoRepository.existsByEvaluacionId(evaluacionId);
    }

    /**
     * Crea (preguntaId == null) o actualiza una pregunta con todas sus
     * opciones. Al actualizar, las opciones anteriores se reemplazan por
     * las nuevas, como hacía el backend PHP.
     *
     * @return id de la pregunta guardada
     */
    public Integer guardarPregunta(
            Integer evaluacionId,
            Integer preguntaId,
            String enunciado,
            List<OpcionDatos> opciones) {

        validarPregunta(enunciado, opciones);

        if (evaluacionId == null || !evaluacionRepository.existsById(evaluacionId)) {
            throw new RecursoNoEncontradoException("La evaluación no existe.");
        }

        Pregunta pregunta;

        if (preguntaId == null) {
            pregunta = new Pregunta();
            pregunta.setEvaluacionId(evaluacionId);
            pregunta.setOrden(preguntaRepository.maxOrden(evaluacionId) + 1);
        } else {
            pregunta = preguntaRepository.findById(preguntaId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("La pregunta no existe."));

            if (!pregunta.getEvaluacionId().equals(evaluacionId)) {
                throw new IllegalArgumentException("La pregunta no pertenece a esta evaluación.");
            }

            // Se borran antes de insertar las nuevas: (pregunta_id, orden) es único
            opcionRepository.deleteAllInBatch(opcionRepository.findByPreguntaIdOrderByOrdenAsc(preguntaId));
        }

        pregunta.setEnunciado(enunciado.trim());
        Pregunta guardada = preguntaRepository.saveAndFlush(pregunta);

        List<Opcion> nuevas = new ArrayList<>();
        for (int i = 0; i < opciones.size(); i++) {
            Opcion opcion = new Opcion();
            opcion.setPregunta(guardada);
            opcion.setTexto(opciones.get(i).texto().trim());
            opcion.setEsCorrecta(opciones.get(i).correcta());
            opcion.setOrden(i + 1);
            nuevas.add(opcion);
        }
        opcionRepository.saveAllAndFlush(nuevas);

        return guardada.getId();
    }

    /** Elimina una pregunta con sus opciones y renumera las demás. */
    public void eliminarPregunta(Integer preguntaId) {

        Pregunta pregunta = preguntaRepository.findById(preguntaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La pregunta no existe."));

        Integer evaluacionId = pregunta.getEvaluacionId();
        Evaluacion evaluacion = evaluacionRepository.findById(evaluacionId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La evaluación no existe."));

        if (evaluacion.getEstado() == Evaluacion.EstadoEvaluacion.activo
                && preguntaRepository.countByEvaluacionId(evaluacionId) <= 1) {
            throw new IllegalArgumentException(
                    "No puedes eliminar la única pregunta de una evaluación activa. "
                            + "Desactívala primero o agrega otra pregunta.");
        }

        opcionRepository.deleteAllInBatch(opcionRepository.findByPreguntaIdOrderByOrdenAsc(preguntaId));
        preguntaRepository.delete(pregunta);
        preguntaRepository.flush();

        renumerar(preguntaRepository.findByEvaluacionIdOrderByOrdenAscIdAsc(evaluacionId));
    }

    /** Mueve una pregunta una posición arriba (-1) o abajo (+1). */
    public void moverPregunta(Integer preguntaId, int direccion) {

        Pregunta pregunta = preguntaRepository.findById(preguntaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La pregunta no existe."));

        List<Pregunta> preguntas = new ArrayList<>(
                preguntaRepository.findByEvaluacionIdOrderByOrdenAscIdAsc(pregunta.getEvaluacionId()));

        int actual = -1;
        for (int i = 0; i < preguntas.size(); i++) {
            if (preguntas.get(i).getId().equals(preguntaId)) {
                actual = i;
                break;
            }
        }

        int destino = actual + Integer.signum(direccion);

        if (actual < 0 || destino < 0 || destino >= preguntas.size()) {
            return; // ya está en el extremo
        }

        preguntas.set(actual, preguntas.get(destino));
        preguntas.set(destino, pregunta);

        renumerar(preguntas);
    }

    /**
     * Deja el orden 1..n según la posición en la lista. Primero pasa por
     * valores negativos para no chocar con el índice único.
     */
    private void renumerar(List<Pregunta> preguntas) {
        for (int i = 0; i < preguntas.size(); i++) {
            preguntas.get(i).setOrden(-(i + 1));
        }
        preguntaRepository.saveAllAndFlush(preguntas);

        for (int i = 0; i < preguntas.size(); i++) {
            preguntas.get(i).setOrden(i + 1);
        }
        preguntaRepository.saveAllAndFlush(preguntas);
    }

    // ============================================================
    // VALIDACIÓN SIN BASE DE DATOS (PreguntaServiceTest)
    // ============================================================

    public static void validarPregunta(String enunciado, List<OpcionDatos> opciones) {

        if (enunciado == null || enunciado.isBlank()) {
            throw new IllegalArgumentException("El enunciado de la pregunta es obligatorio.");
        }
        if (enunciado.trim().length() > MAX_ENUNCIADO) {
            throw new IllegalArgumentException(
                    "El enunciado no puede superar " + MAX_ENUNCIADO + " caracteres.");
        }
        if (opciones == null || opciones.size() < MIN_OPCIONES) {
            throw new IllegalArgumentException(
                    "La pregunta debe tener al menos " + MIN_OPCIONES + " opciones.");
        }

        int correctas = 0;

        for (int i = 0; i < opciones.size(); i++) {
            OpcionDatos opcion = opciones.get(i);
            if (opcion == null || opcion.texto() == null || opcion.texto().isBlank()) {
                throw new IllegalArgumentException("La opción " + (i + 1) + " está vacía.");
            }
            if (opcion.texto().trim().length() > MAX_TEXTO_OPCION) {
                throw new IllegalArgumentException("La opción " + (i + 1)
                        + " supera " + MAX_TEXTO_OPCION + " caracteres.");
            }
            if (opcion.correcta()) {
                correctas++;
            }
        }

        if (correctas != 1) {
            throw new IllegalArgumentException(
                    "Marca exactamente una opción correcta (hay " + correctas + ").");
        }
    }
}
