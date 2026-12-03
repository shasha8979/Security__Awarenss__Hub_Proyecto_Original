package com.sah.views;

import com.sah.dto.ResultadoIntentoDTO;
import com.sah.model.Empresa;
import com.sah.model.Evaluacion;
import com.sah.service.EmpresaService;
import com.sah.service.EvaluacionService;
import com.sah.service.ResultadoService;
import com.sah.service.ResultadoService.FiltroResultados;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Consulta de resultados: un registro por intento de evaluación
 * (intentos_evaluacion), con filtros y exportación a CSV.
 * Ruta: /vaadin/resultados
 */
@Route(value = "resultados", layout = LayoutVaadin.class)
@PageTitle("Resultados | Security Awareness Hub")
public class ResultadosView extends VerticalLayout {

    private static final String TODOS = "Todos";
    private static final String APROBADOS = "Aprobados";
    private static final String NO_APROBADOS = "No aprobados";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ResultadoService resultadoService;

    private final ComboBox<Evaluacion> evaluacion = new ComboBox<>("Evaluación");
    private final ComboBox<Empresa> empresa = new ComboBox<>("Empresa");
    private final Select<String> estado = new Select<>();
    private final Checkbox soloMejor = new Checkbox("Solo el mejor intento de cada estudiante");

    private final HorizontalLayout indicadores = new HorizontalLayout();
    private final Grid<ResultadoIntentoDTO> grid = new Grid<>();

    public ResultadosView(ResultadoService resultadoService,
                          EvaluacionService evaluacionService,
                          EmpresaService empresaService) {

        this.resultadoService = resultadoService;

        setPadding(true);
        setSpacing(true);

        H2 titulo = new H2("Resultados de evaluaciones");
        Paragraph subtitulo = new Paragraph("Cada fila es un intento enviado por un estudiante. "
                + "El puntaje es el porcentaje de respuestas correctas.");
        subtitulo.addClassName("sah-subtitulo");

        evaluacion.setItems(evaluacionService.listarEvaluaciones(null));
        evaluacion.setItemLabelGenerator(Evaluacion::getTitulo);
        evaluacion.setClearButtonVisible(true);
        evaluacion.setPlaceholder("Todas");
        evaluacion.setWidth("320px");

        empresa.setItems(empresaService.listarEmpresas());
        empresa.setItemLabelGenerator(Empresa::getNombre);
        empresa.setClearButtonVisible(true);
        empresa.setPlaceholder("Todas");

        estado.setLabel("Resultado");
        estado.setItems(TODOS, APROBADOS, NO_APROBADOS);
        estado.setValue(TODOS);

        evaluacion.addValueChangeListener(e -> actualizar());
        empresa.addValueChangeListener(e -> actualizar());
        estado.addValueChangeListener(e -> actualizar());
        soloMejor.addValueChangeListener(e -> actualizar());

        Anchor exportar = new Anchor(DownloadHandler.fromInputStream(evento -> {
            byte[] csv = resultadoService.exportarResultadosCsv(filtro()).getBytes(StandardCharsets.UTF_8);
            return new DownloadResponse(new ByteArrayInputStream(csv),
                    "resultados_evaluaciones.csv", "text/csv; charset=UTF-8", csv.length);
        }), "");
        exportar.add(new Button("Exportar CSV", VaadinIcon.DOWNLOAD.create()));

        HorizontalLayout filtros = new HorizontalLayout(evaluacion, empresa, estado, soloMejor, exportar);
        filtros.setAlignItems(FlexComponent.Alignment.BASELINE);
        filtros.setWrap(true);

        indicadores.setWidthFull();
        indicadores.setWrap(true);

        configurarTabla();

        add(titulo, subtitulo, filtros, indicadores, grid);
        actualizar();
    }

    private FiltroResultados filtro() {
        Boolean aprobado = switch (estado.getValue() == null ? TODOS : estado.getValue()) {
            case APROBADOS -> Boolean.TRUE;
            case NO_APROBADOS -> Boolean.FALSE;
            default -> null;
        };
        return new FiltroResultados(
                evaluacion.getValue() == null ? null : evaluacion.getValue().getId(),
                empresa.getValue() == null ? null : empresa.getValue().getId(),
                aprobado,
                soloMejor.getValue());
    }

    private void actualizar() {

        List<ResultadoIntentoDTO> resultados = resultadoService.listarResultados(filtro());
        grid.setItems(resultados);

        long aprobados = resultados.stream().filter(ResultadoIntentoDTO::aprobado).count();
        long estudiantes = resultados.stream().map(ResultadoIntentoDTO::usuarioId).distinct().count();
        int promedio = (int) Math.round(resultados.stream()
                .mapToInt(ResultadoIntentoDTO::puntaje).average().orElse(0));

        indicadores.removeAll();
        indicadores.add(
                tarjeta(String.valueOf(resultados.size()), "Intentos"),
                tarjeta(String.valueOf(estudiantes), "Estudiantes"),
                tarjeta(String.valueOf(aprobados), "Intentos aprobados"),
                tarjeta(promedio + "%", "Puntaje promedio"));
    }

    private void configurarTabla() {

        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText("No hay intentos con estos filtros.");

        grid.addColumn(r -> r.fecha() == null ? "" : r.fecha().format(FECHA))
                .setHeader("Fecha").setAutoWidth(true).setFlexGrow(0)
                .setComparator(ResultadoIntentoDTO::fecha).setSortable(true);
        grid.addColumn(ResultadoIntentoDTO::estudiante).setHeader("Estudiante").setSortable(true);
        grid.addColumn(ResultadoIntentoDTO::empresa).setHeader("Empresa").setSortable(true);
        grid.addColumn(ResultadoIntentoDTO::evaluacion).setHeader("Evaluación").setSortable(true);
        grid.addColumn(ResultadoIntentoDTO::numeroIntento).setHeader("Intento").setWidth("90px").setFlexGrow(0);
        grid.addColumn(r -> r.correctas() + " / " + r.total()).setHeader("Correctas").setWidth("110px").setFlexGrow(0);
        grid.addColumn(r -> r.puntaje() + "%").setHeader("Puntaje").setWidth("100px").setFlexGrow(0)
                .setComparator(ResultadoIntentoDTO::puntaje).setSortable(true);
        grid.addComponentColumn(r -> {
            Span s = new Span(r.aprobado() ? "Aprobado" : "No aprobado");
            s.addClassName(r.aprobado() ? "sah-insignia-ok" : "sah-insignia-no");
            return s;
        }).setHeader("Resultado").setWidth("130px").setFlexGrow(0);
        grid.addColumn(r -> r.mejorIntento() ? "★" : "").setHeader("Mejor").setWidth("80px").setFlexGrow(0);
    }

    static Div tarjeta(String valor, String etiqueta) {
        Div v = new Div(valor);
        v.addClassName("sah-tarjeta-valor");
        Div e = new Div(etiqueta);
        e.addClassName("sah-tarjeta-etiqueta");
        Div tarjeta = new Div(v, e);
        tarjeta.addClassName("sah-tarjeta");
        return tarjeta;
    }
}
