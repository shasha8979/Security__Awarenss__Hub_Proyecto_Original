package com.sah.views;

import com.sah.dto.EstadisticaEvaluacionDTO;
import com.sah.dto.ResumenResultadosDTO;
import com.sah.service.ResultadoService;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static com.sah.views.ResultadosView.tarjeta;

/**
 * Estadísticas y seguimiento del aprendizaje por evaluación, calculadas
 * con los intentos registrados. Ruta: /vaadin/estadisticas
 */
@Route(value = "estadisticas", layout = LayoutVaadin.class)
@PageTitle("Estadísticas | Security Awareness Hub")
public class EstadisticasView extends VerticalLayout {

    public EstadisticasView(ResultadoService resultadoService) {

        setPadding(true);
        setSpacing(true);

        H2 titulo = new H2("Estadísticas de evaluaciones");
        Paragraph subtitulo = new Paragraph("Seguimiento del aprendizaje con los intentos registrados. "
                + "Un estudiante cuenta como aprobado si aprobó al menos uno de sus intentos.");
        subtitulo.addClassName("sah-subtitulo");

        ResumenResultadosDTO resumen = resultadoService.resumen();

        HorizontalLayout indicadores = new HorizontalLayout(
                tarjeta(String.valueOf(resumen.intentos()), "Intentos registrados"),
                tarjeta(String.valueOf(resumen.estudiantes()), "Estudiantes evaluados"),
                tarjeta(resumen.porcentajeAprobadas() + "%", "Evaluaciones aprobadas ("
                        + resumen.aprobadas() + " de " + resumen.presentaciones() + ")"),
                tarjeta(resumen.promedioPuntaje() + "%", "Puntaje promedio"));
        indicadores.setWidthFull();
        indicadores.setWrap(true);

        Anchor exportar = new Anchor(DownloadHandler.fromInputStream(evento -> {
            byte[] csv = resultadoService.exportarEstadisticasCsv().getBytes(StandardCharsets.UTF_8);
            return new DownloadResponse(new ByteArrayInputStream(csv),
                    "estadisticas_evaluaciones.csv", "text/csv; charset=UTF-8", csv.length);
        }), "");
        exportar.add(new Button("Exportar CSV", VaadinIcon.DOWNLOAD.create()));

        Grid<EstadisticaEvaluacionDTO> grid = new Grid<>();
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText("No hay evaluaciones registradas.");

        grid.addColumn(EstadisticaEvaluacionDTO::evaluacion).setHeader("Evaluación").setFlexGrow(2).setSortable(true);
        grid.addColumn(EstadisticaEvaluacionDTO::curso).setHeader("Curso").setFlexGrow(2).setSortable(true);
        grid.addColumn(e -> "activo".equals(e.estado()) ? "Activa" : "Inactiva").setHeader("Estado").setAutoWidth(true);
        grid.addColumn(EstadisticaEvaluacionDTO::preguntas).setHeader("Preguntas").setAutoWidth(true);
        grid.addColumn(EstadisticaEvaluacionDTO::estudiantes).setHeader("Estudiantes").setAutoWidth(true)
                .setComparator(EstadisticaEvaluacionDTO::estudiantes).setSortable(true);
        grid.addColumn(EstadisticaEvaluacionDTO::intentos).setHeader("Intentos").setAutoWidth(true);
        grid.addColumn(e -> e.intentosPorEstudiante()).setHeader("Intentos / estudiante").setAutoWidth(true);
        grid.addColumn(e -> e.promedioPuntaje() + "%").setHeader("Puntaje promedio").setAutoWidth(true)
                .setComparator(EstadisticaEvaluacionDTO::promedioPuntaje).setSortable(true);
        grid.addColumn(e -> e.promedioMejor() + "%").setHeader("Promedio mejor intento").setAutoWidth(true);
        grid.addColumn(e -> e.porcentajeAprobacion() + "%").setHeader("Se aprueba con").setAutoWidth(true);
        grid.addComponentColumn(e -> {
            ProgressBar barra = new ProgressBar(0, 100, e.porcentajeAprobados());
            barra.setWidth("90px");
            HorizontalLayout celda = new HorizontalLayout(barra,
                    new com.vaadin.flow.component.html.Span(e.porcentajeAprobados() + "% (" + e.aprobados() + ")"));
            celda.setAlignItems(Alignment.CENTER);
            return celda;
        }).setHeader("Estudiantes aprobados").setAutoWidth(true)
                .setComparator(EstadisticaEvaluacionDTO::porcentajeAprobados).setSortable(true);
        grid.addComponentColumn(e -> {
            Button preguntas = new Button("Preguntas",
                    ev -> UI.getCurrent().navigate(PreguntasView.class, e.evaluacionId()));
            preguntas.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            return preguntas;
        }).setHeader("").setAutoWidth(true);

        grid.setItems(resultadoService.estadisticasPorEvaluacion());

        add(titulo, subtitulo, indicadores, exportar, grid);
    }
}
