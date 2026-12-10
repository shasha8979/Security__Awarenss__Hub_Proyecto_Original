package com.sah.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Datos de la consola de seguimiento (estilo SIEM) del administrador de
 * empresa. Todo sale de registros reales de su empresa: asignaciones,
 * lecciones completadas e intentos de evaluación. Si no hay datos, los
 * indicadores quedan en cero (no se inventan cifras).
 *
 * Los segmentos de las gráficas de torta ya vienen calculados
 * (porcentaje e inicio), para que la plantilla solo dibuje.
 */
public record ConsolaEmpresaDTO(
        String empresa,
        Indicadores indicadores,
        List<Segmento> estadoAsignaciones,
        List<Segmento> nivelesRiesgo,
        List<AvanceCapacitacion> porCapacitacion,
        List<ActividadDia> actividad,
        List<Evento> eventos,
        List<EstudianteRiesgo> estudiantes
) {

    public record Indicadores(
            int porcentajeGeneral,
            long estudiantes,
            long estudiantesActivos,
            long asignaciones,
            long completadas,
            long enProgreso,
            long pendientes,
            long leccionesCompletadas,
            long evaluacionesPresentadas,
            int promedioEvaluaciones,
            int tasaAprobacion,
            long estudiantesCriticos
    ) {
    }

    /**
     * Porción de una gráfica de torta. inicio y porcentaje van de 0 a 100
     * sobre la circunferencia; clave es el nombre de la clase CSS del color.
     */
    public record Segmento(
            String clave,
            String etiqueta,
            long cantidad,
            double porcentaje,
            double inicio
    ) {
        /** Porcentaje redondeado para mostrar. */
        public long porcentajeEntero() {
            return Math.round(porcentaje);
        }
    }

    public record AvanceCapacitacion(
            String titulo,
            String tipo,
            long asignadas,
            long completadas,
            int porcentaje
    ) {
    }

    /** Eventos de un día (lecciones completadas + evaluaciones presentadas). */
    public record ActividadDia(
            LocalDate fecha,
            long eventos,
            int alturaRelativa
    ) {
    }

    /**
     * Línea del registro de eventos. severidad: info, ok, warn o alerta
     * (clase CSS y etiqueta del chip).
     */
    public record Evento(
            LocalDateTime fecha,
            String severidad,
            String estudiante,
            String descripcion
    ) {
    }

    /** nivel: critico, riesgo, avanzando, al-dia o sin-asignar. */
    public record EstudianteRiesgo(
            String nombre,
            String correo,
            boolean activo,
            long asignaciones,
            long completadas,
            int porcentaje,
            String nivel,
            String nivelEtiqueta,
            LocalDateTime ultimaActividad
    ) {
    }
}
