package com.sah.service;

import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Evaluacion;
import com.sah.model.Opcion;
import com.sah.model.Pregunta;
import com.sah.repository.EvaluacionRepository;
import com.sah.repository.IntentoEvaluacionRepository;
import com.sah.repository.OpcionRepository;
import com.sah.repository.PreguntaRepository;
import com.sah.service.PreguntaService.OpcionDatos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de las reglas de preguntas y opciones.
 */
class PreguntaServiceTest {

    private PreguntaRepository preguntaRepository;
    private OpcionRepository opcionRepository;
    private EvaluacionRepository evaluacionRepository;
    private PreguntaService servicio;

    @BeforeEach
    void preparar() {
        preguntaRepository = mock(PreguntaRepository.class);
        opcionRepository = mock(OpcionRepository.class);
        evaluacionRepository = mock(EvaluacionRepository.class);
        servicio = new PreguntaService(preguntaRepository, opcionRepository,
                evaluacionRepository, mock(IntentoEvaluacionRepository.class));

        when(preguntaRepository.saveAndFlush(any())).thenAnswer(i -> {
            Pregunta p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(50);
            }
            return p;
        });
    }

    private static List<OpcionDatos> opciones(boolean... correctas) {
        List<OpcionDatos> lista = new ArrayList<>();
        for (int i = 0; i < correctas.length; i++) {
            lista.add(new OpcionDatos("Opción " + (i + 1), correctas[i]));
        }
        return lista;
    }

    private static Pregunta pregunta(int id, int evaluacionId, int orden) {
        Pregunta p = new Pregunta();
        p.setId(id);
        p.setEvaluacionId(evaluacionId);
        p.setOrden(orden);
        p.setEnunciado("Pregunta " + id);
        return p;
    }

    private static Evaluacion evaluacion(int id, Evaluacion.EstadoEvaluacion estado) {
        Evaluacion e = new Evaluacion();
        e.setId(id);
        e.setEstado(estado);
        return e;
    }

    // ---------- Validación ----------

    @Test
    @DisplayName("Una pregunta con enunciado, 2 opciones y 1 correcta es válida")
    void preguntaValida() {
        assertDoesNotThrow(() -> PreguntaService.validarPregunta("¿Qué es phishing?", opciones(true, false)));
    }

    @Test
    @DisplayName("Rechaza el enunciado vacío")
    void enunciadoVacio() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> PreguntaService.validarPregunta("   ", opciones(true, false)));
        assertTrue(e.getMessage().contains("enunciado"));
    }

    @Test
    @DisplayName("Rechaza menos de 2 opciones")
    void pocasOpciones() {
        assertThrows(IllegalArgumentException.class,
                () -> PreguntaService.validarPregunta("Pregunta", opciones(true)));
    }

    @Test
    @DisplayName("Rechaza una opción vacía e indica cuál")
    void opcionVacia() {
        List<OpcionDatos> lista = List.of(new OpcionDatos("Sí", true), new OpcionDatos(" ", false));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> PreguntaService.validarPregunta("Pregunta", lista));
        assertTrue(e.getMessage().contains("opción 2"));
    }

    @Test
    @DisplayName("Rechaza opciones de más de 255 caracteres (VARCHAR(255))")
    void opcionLarga() {
        List<OpcionDatos> lista = List.of(new OpcionDatos("x".repeat(256), true), new OpcionDatos("No", false));
        assertThrows(IllegalArgumentException.class, () -> PreguntaService.validarPregunta("Pregunta", lista));
    }

    @Test
    @DisplayName("Exige exactamente una opción correcta")
    void unaCorrecta() {
        assertThrows(IllegalArgumentException.class,
                () -> PreguntaService.validarPregunta("Pregunta", opciones(false, false)));
        assertThrows(IllegalArgumentException.class,
                () -> PreguntaService.validarPregunta("Pregunta", opciones(true, true, false)));
    }

    // ---------- Guardar ----------

    @Test
    @DisplayName("Una pregunta nueva va al final y guarda sus opciones en orden 1..n")
    @SuppressWarnings("unchecked")
    void crearPregunta() {
        when(evaluacionRepository.existsById(7)).thenReturn(true);
        when(preguntaRepository.maxOrden(7)).thenReturn(3);

        Integer id = servicio.guardarPregunta(7, null, "  ¿Qué hacer? ",
                List.of(new OpcionDatos(" Reportar ", true), new OpcionDatos("Ignorar", false)));

        assertEquals(50, id);

        ArgumentCaptor<Pregunta> pregunta = ArgumentCaptor.forClass(Pregunta.class);
        verify(preguntaRepository).saveAndFlush(pregunta.capture());
        assertEquals(4, pregunta.getValue().getOrden());
        assertEquals("¿Qué hacer?", pregunta.getValue().getEnunciado());

        ArgumentCaptor<List<Opcion>> guardadas = ArgumentCaptor.forClass(List.class);
        verify(opcionRepository).saveAllAndFlush(guardadas.capture());
        List<Opcion> lista = guardadas.getValue();
        assertEquals(2, lista.size());
        assertEquals("Reportar", lista.get(0).getTexto());
        assertEquals(1, lista.get(0).getOrden());
        assertTrue(lista.get(0).getEsCorrecta());
        assertEquals(2, lista.get(1).getOrden());

        verify(opcionRepository, never()).deleteAllInBatch(any());
    }

    @Test
    @DisplayName("Al editar, borra las opciones anteriores antes de guardar las nuevas")
    void editarPregunta() {
        Pregunta existente = pregunta(10, 7, 1);
        List<Opcion> anteriores = List.of(new Opcion(), new Opcion());

        when(evaluacionRepository.existsById(7)).thenReturn(true);
        when(preguntaRepository.findById(10)).thenReturn(Optional.of(existente));
        when(opcionRepository.findByPreguntaIdOrderByOrdenAsc(10)).thenReturn(anteriores);

        servicio.guardarPregunta(7, 10, "Nuevo enunciado", opciones(false, true));

        var orden = org.mockito.Mockito.inOrder(opcionRepository);
        orden.verify(opcionRepository).deleteAllInBatch(anteriores);
        orden.verify(opcionRepository).saveAllAndFlush(any());
        assertEquals("Nuevo enunciado", existente.getEnunciado());
    }

    @Test
    @DisplayName("No deja editar una pregunta desde otra evaluación")
    void preguntaDeOtraEvaluacion() {
        when(evaluacionRepository.existsById(7)).thenReturn(true);
        when(preguntaRepository.findById(10)).thenReturn(Optional.of(pregunta(10, 99, 1)));

        assertThrows(IllegalArgumentException.class,
                () -> servicio.guardarPregunta(7, 10, "Enunciado", opciones(true, false)));
        verify(opcionRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("Falla si la evaluación no existe")
    void evaluacionInexistente() {
        when(evaluacionRepository.existsById(7)).thenReturn(false);
        assertThrows(RecursoNoEncontradoException.class,
                () -> servicio.guardarPregunta(7, null, "Enunciado", opciones(true, false)));
    }

    // ---------- Eliminar y ordenar ----------

    @Test
    @DisplayName("No elimina la única pregunta de una evaluación activa")
    void unicaPreguntaActiva() {
        when(preguntaRepository.findById(10)).thenReturn(Optional.of(pregunta(10, 7, 1)));
        when(evaluacionRepository.findById(7)).thenReturn(Optional.of(evaluacion(7, Evaluacion.EstadoEvaluacion.activo)));
        when(preguntaRepository.countByEvaluacionId(7)).thenReturn(1L);

        assertThrows(IllegalArgumentException.class, () -> servicio.eliminarPregunta(10));
        verify(preguntaRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Al eliminar, renumera las demás preguntas sin huecos")
    void eliminarRenumera() {
        Pregunta p1 = pregunta(1, 7, 1);
        Pregunta p3 = pregunta(3, 7, 3);

        when(preguntaRepository.findById(2)).thenReturn(Optional.of(pregunta(2, 7, 2)));
        when(evaluacionRepository.findById(7)).thenReturn(Optional.of(evaluacion(7, Evaluacion.EstadoEvaluacion.inactivo)));
        when(preguntaRepository.findByEvaluacionIdOrderByOrdenAscIdAsc(7)).thenReturn(List.of(p1, p3));

        servicio.eliminarPregunta(2);

        assertEquals(1, p1.getOrden());
        assertEquals(2, p3.getOrden());
    }

    @Test
    @DisplayName("Mover hacia arriba intercambia el orden con la anterior")
    void moverArriba() {
        Pregunta p1 = pregunta(1, 7, 1);
        Pregunta p2 = pregunta(2, 7, 2);
        Pregunta p3 = pregunta(3, 7, 3);

        when(preguntaRepository.findById(3)).thenReturn(Optional.of(p3));
        when(preguntaRepository.findByEvaluacionIdOrderByOrdenAscIdAsc(7)).thenReturn(List.of(p1, p2, p3));

        servicio.moverPregunta(3, -1);

        assertEquals(1, p1.getOrden());
        assertEquals(3, p2.getOrden());
        assertEquals(2, p3.getOrden());
    }

    @Test
    @DisplayName("Mover la primera hacia arriba no cambia nada")
    void moverEnElExtremo() {
        Pregunta p1 = pregunta(1, 7, 1);
        when(preguntaRepository.findById(1)).thenReturn(Optional.of(p1));
        when(preguntaRepository.findByEvaluacionIdOrderByOrdenAscIdAsc(7)).thenReturn(List.of(p1, pregunta(2, 7, 2)));

        servicio.moverPregunta(1, -1);

        assertEquals(1, p1.getOrden());
        verify(preguntaRepository, never()).saveAllAndFlush(any());
    }
}
