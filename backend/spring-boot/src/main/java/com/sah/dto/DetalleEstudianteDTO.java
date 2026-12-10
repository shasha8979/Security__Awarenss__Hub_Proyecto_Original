package com.sah.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Progreso completo de un estudiante, para el administrador de su empresa
 * (Seguimiento → clic en el estudiante).
 */
public record DetalleEstudianteDTO(
        Integer id,
        String nombre,
        String correo,
        String estado,
        List<Capacitacion> capacitaciones
) {

    /**
     * Un curso o una evaluación asignada.
     *
     * Cursos: lecciones vistas de la ruta de aprendizaje y su evaluación
     * final (si la tiene). Evaluaciones sueltas: solo los intentos.
     *
     * @param evaluacion   título de la evaluación, o null si no hay cuestionario
     * @param mejorPuntaje mejor nota de 0 a 100 entre los intentos (null sin intentos)
     * @param aprobado     true si algún intento alcanzó el mínimo; null sin intentos
     */
    public record Capacitacion(
            String tipo,
            String titulo,
            String estado,
            LocalDateTime fechaAsignacion,
            int leccionesTotal,
            int leccionesCompletadas,
            String evaluacion,
            Integer minimo,
            int intentos,
            Integer mejorPuntaje,
            Integer ultimoPuntaje,
            Boolean aprobado,
            LocalDateTime ultimoIntento
    ) {

        public boolean esCurso() {
            return "curso".equals(tipo);
        }

        public int porcentajeLecciones() {
            return Porcentaje.de(leccionesCompletadas, leccionesTotal);
        }

        public String estadoTexto() {
            return switch (estado) {
                case "completado" -> "Completada";
                case "progreso" -> "En progreso";
                default -> "Pendiente";
            };
        }
    }

    public long completadas() {
        return capacitaciones.stream().filter(c -> "completado".equals(c.estado())).count();
    }

    public int porcentajeCompletado() {
        return Porcentaje.de(completadas(), capacitaciones.size());
    }

    /** Promedio de la mejor nota de cada evaluación presentada; null si no ha presentado ninguna. */
    public Integer promedioEvaluaciones() {
        return capacitaciones.stream()
                .map(Capacitacion::mejorPuntaje)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .average()
                .stream()
                .mapToObj(promedio -> (int) Math.round(promedio))
                .findFirst()
                .orElse(null);
    }

    public long evaluacionesAprobadas() {
        return capacitaciones.stream().filter(c -> Boolean.TRUE.equals(c.aprobado())).count();
    }

    public long evaluacionesPresentadas() {
        return capacitaciones.stream().filter(c -> c.intentos() > 0).count();
    }
}
