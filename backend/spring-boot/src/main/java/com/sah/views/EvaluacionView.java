
package com.sah.views;

import com.sah.model.Evaluacion;
import com.sah.model.Curso;
import com.sah.service.CursoService;
import com.sah.service.EvaluacionService;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import com.vaadin.flow.server.auth.AccessDeniedErrorRouter;

import jakarta.annotation.security.RolesAllowed;

@Route(value = "evaluaciones", layout = MainLayout.class)
@PageTitle("Evaluaciones | Security Awareness Hub")
@RolesAllowed("ADMIN")
@AccessDeniedErrorRouter
public class EvaluacionView extends VerticalLayout {

    private final EvaluacionService evaluacionService;
    private final CursoService cursoService;

    private final Grid<Evaluacion> grid = new Grid<>(Evaluacion.class, false);

    private final TextField titulo = new TextField("Título");
    private final TextArea descripcion = new TextArea("Descripción");
    private final ComboBox<Curso> curso = new ComboBox<>("Curso asociado");
    private final IntegerField porcentajeAprobacion =
            new IntegerField("Porcentaje de aprobación");

    private final Button guardar = new Button("Guardar evaluación");
    private final Button cancelar = new Button("Cancelar");

    private Evaluacion evaluacionActual;

    public EvaluacionView(
            EvaluacionService evaluacionService,
            CursoService cursoService) {

        this.evaluacionService = evaluacionService;
        this.cursoService = cursoService;

        crearFormulario();
        configurarTabla();
        actualizarTabla();

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        // El menu y el encabezado los aporta MainLayout (layout de la ruta)
        add(
                new H1("Gestión de evaluaciones"),
                new Paragraph("Administra las evaluaciones de los cursos."),
                crearFormularioLayout(),
                grid
        );
    }

    private void crearFormulario() {

        titulo.setWidthFull();

        descripcion.setWidthFull();
        descripcion.setMaxLength(5000);

        curso.setItems(cursoService.listarCursos());
        curso.setItemLabelGenerator(Curso::getTitulo);
        curso.setWidthFull();
        curso.setPlaceholder("Selecciona un curso");

        porcentajeAprobacion.setMin(0);
        porcentajeAprobacion.setMax(100);
        porcentajeAprobacion.setValue(70);
        porcentajeAprobacion.setWidthFull();

        guardar.addClickListener(event -> guardarEvaluacion());
        cancelar.addClickListener(event -> limpiarFormulario());
    }

   private HorizontalLayout crearFormularioLayout() {

    VerticalLayout formulario = new VerticalLayout();

    formulario.setPadding(true);
    formulario.setSpacing(true);
    formulario.setWidth("100%");
    formulario.setMaxWidth("850px");

    titulo.setWidthFull();
    descripcion.setWidthFull();
    curso.setWidthFull();
    porcentajeAprobacion.setWidthFull();

    HorizontalLayout botones = new HorizontalLayout(guardar, cancelar);
    botones.setSpacing(true);

    formulario.add(
            titulo,
            descripcion,
            curso,
            porcentajeAprobacion,
            botones
    );

    HorizontalLayout contenedor = new HorizontalLayout(formulario);
    contenedor.setWidthFull();

    return contenedor;
}

    private void configurarTabla() {

        grid.addColumn(Evaluacion::getId)
                .setHeader("ID");

        grid.addColumn(Evaluacion::getTitulo)
                .setHeader("Título");

        grid.addColumn(evaluacion ->
                evaluacion.getCursoId() == null
                        ? "Sin curso"
                        : evaluacionService.tituloCurso(evaluacion.getCursoId()))
                .setHeader("Curso");

        grid.addColumn(Evaluacion::getPorcentajeAprobacion)
                .setHeader("Aprobación (%)");

        grid.addColumn(evaluacion ->
                evaluacion.getEstado().name())
                .setHeader("Estado");

        grid.addComponentColumn(evaluacion -> {

            Button editar = new Button("Editar");

            editar.addClickListener(event ->
                    cargarEvaluacion(evaluacion));

            return editar;

        }).setHeader("Acciones");

        grid.setWidthFull();
    }

    private void actualizarTabla() {
        grid.setItems(evaluacionService.listarEvaluaciones(null));
    }

    private void guardarEvaluacion() {

        if (titulo.isEmpty()
                || descripcion.isEmpty()
                || curso.isEmpty()
                || porcentajeAprobacion.isEmpty()) {

            Notification.show(
                    "Completa todos los campos obligatorios."
            );

            return;
        }

        // Se guarda con EvaluacionService: mismas reglas que la API (curso
        // existente y activo, título único en el curso, porcentaje 0-100)
        Evaluacion evaluacion = new Evaluacion();

        evaluacion.setTitulo(titulo.getValue().trim());
        evaluacion.setDescripcion(descripcion.getValue().trim());
        evaluacion.setCursoId(curso.getValue().getId());
        evaluacion.setPorcentajeAprobacion(
                porcentajeAprobacion.getValue()
        );

        try {
            if (evaluacionActual == null) {
                evaluacionService.registrarEvaluacion(evaluacion);
            } else {
                evaluacionService.actualizarEvaluacion(evaluacionActual.getId(), evaluacion);
            }
        } catch (IllegalArgumentException e) {
            // Datos no válidos o título repetido (DatoDuplicadoException)
            Notification.show(e.getMessage(), 5000, Notification.Position.MIDDLE);
            return;
        }

        Notification.show("Evaluación guardada correctamente.");

        limpiarFormulario();
        actualizarTabla();
    }

    private void cargarEvaluacion(Evaluacion evaluacion) {

        evaluacionActual = evaluacion;

        titulo.setValue(evaluacion.getTitulo());
        descripcion.setValue(evaluacion.getDescripcion());

        curso.getListDataView().getItems()
                .filter(c -> c.getId().equals(evaluacion.getCursoId()))
                .findFirst()
                .ifPresent(curso::setValue);

        porcentajeAprobacion.setValue(
                evaluacion.getPorcentajeAprobacion()
        );

        guardar.setText("Actualizar evaluación");
    }

    private void limpiarFormulario() {

        evaluacionActual = null;

        titulo.clear();
        descripcion.clear();
        curso.clear();

        porcentajeAprobacion.setValue(70);

        guardar.setText("Guardar evaluación");
    }
}
