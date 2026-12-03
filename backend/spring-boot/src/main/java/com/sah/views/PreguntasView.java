package com.sah.views;

import com.sah.model.Evaluacion;
import com.sah.model.Opcion;
import com.sah.model.Pregunta;
import com.sah.service.EvaluacionService;
import com.sah.service.PreguntaService;
import com.sah.service.PreguntaService.OpcionDatos;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Administración de las preguntas de una evaluación y de sus opciones de
 * respuesta. Ruta: /vaadin/preguntas/{idEvaluacion} (sin id, se elige la
 * evaluación en la lista).
 *
 * Las reglas están en PreguntaService; esta vista solo muestra los
 * mensajes que devuelve.
 */
@Route(value = "preguntas", layout = LayoutVaadin.class)
@PageTitle("Preguntas | Security Awareness Hub")
public class PreguntasView extends VerticalLayout implements HasUrlParameter<Integer> {

    private final EvaluacionService evaluacionService;
    private final PreguntaService preguntaService;

    private Evaluacion evaluacion;
    private Integer preguntaEnEdicion;

    private final ComboBox<Evaluacion> selector = new ComboBox<>("Evaluación");
    private final Paragraph resumen = new Paragraph();
    private final Div avisos = new Div();

    private final VerticalLayout editor = new VerticalLayout();
    private final H3 tituloEditor = new H3("Nueva pregunta");
    private final TextArea enunciado = new TextArea("Enunciado");
    private final VerticalLayout contenedorOpciones = new VerticalLayout();
    private final List<FilaOpcion> filas = new ArrayList<>();

    private final Grid<Pregunta> grid = new Grid<>();

    public PreguntasView(EvaluacionService evaluacionService, PreguntaService preguntaService) {

        this.evaluacionService = evaluacionService;
        this.preguntaService = preguntaService;

        setPadding(true);
        setSpacing(true);

        H2 titulo = new H2("Preguntas y opciones");
        Paragraph subtitulo = new Paragraph(
                "Crea, edita, ordena y elimina las preguntas de cada evaluación y sus opciones de respuesta.");
        subtitulo.addClassName("sah-subtitulo");

        configurarSelector();
        configurarEditor();
        configurarTabla();

        Anchor volver = new Anchor("/evaluaciones", "← Volver a la lista de evaluaciones");
        volver.setRouterIgnore(true);

        resumen.addClassName("sah-subtitulo");

        add(volver, titulo, subtitulo, selector, resumen, avisos, editor, new H3("Preguntas registradas"), grid);
    }

    @Override
    public void setParameter(BeforeEvent event, @OptionalParameter Integer evaluacionId) {

        selector.setItems(evaluacionService.listarEvaluaciones(null));

        if (evaluacionId == null) {
            evaluacion = null;
            mostrarEvaluacion();
            return;
        }

        try {
            evaluacion = evaluacionService.buscarPorId(evaluacionId);
        } catch (IllegalArgumentException e) {
            evaluacion = null;
            error("La evaluación " + evaluacionId + " no existe.");
        }

        mostrarEvaluacion();
    }

    // ============================================================
    // SELECCIÓN DE EVALUACIÓN
    // ============================================================

    private void configurarSelector() {
        selector.setItemLabelGenerator(e -> e.getTitulo()
                + (e.getEstado() == Evaluacion.EstadoEvaluacion.activo ? "" : " (inactiva)"));
        selector.setPlaceholder("Elige una evaluación");
        selector.setWidth("460px");
        selector.addValueChangeListener(evento -> {
            if (evento.isFromClient() && evento.getValue() != null) {
                UI.getCurrent().navigate(PreguntasView.class, evento.getValue().getId());
            }
        });
    }

    private void mostrarEvaluacion() {

        boolean hayEvaluacion = evaluacion != null;
        editor.setVisible(hayEvaluacion);
        grid.setVisible(hayEvaluacion);
        avisos.removeAll();

        if (!hayEvaluacion) {
            selector.clear();
            resumen.setText("Elige una evaluación para ver sus preguntas.");
            grid.setItems(List.of());
            return;
        }

        selector.setValue(selector.getListDataView().getItems()
                .filter(e -> e.getId().equals(evaluacion.getId()))
                .findFirst().orElse(null));

        limpiarEditor();
        actualizarTabla();
    }

    private void actualizarTabla() {

        List<Pregunta> preguntas = preguntaService.listarPreguntas(evaluacion.getId());
        grid.setItems(preguntas);

        // Se vuelve a leer: eliminar o reordenar no cambia el estado, pero así el resumen es fiel
        evaluacion = evaluacionService.buscarPorId(evaluacion.getId());

        resumen.setText(evaluacionService.tituloCurso(evaluacion.getCursoId())
                + " · " + (evaluacion.getEstado() == Evaluacion.EstadoEvaluacion.activo ? "Activa" : "Inactiva")
                + " · se aprueba con " + evaluacion.getPorcentajeAprobacion() + "%"
                + " · " + preguntas.size() + " pregunta(s)");

        avisos.removeAll();
        if (evaluacion.getEstado() == Evaluacion.EstadoEvaluacion.activo && preguntas.isEmpty()) {
            avisos.add(aviso("La evaluación está activa pero no tiene preguntas: los estudiantes no podrán presentarla."));
        }
        if (preguntaService.tieneIntentos(evaluacion.getId())) {
            avisos.add(aviso("Esta evaluación ya tiene intentos registrados. Cambiar las preguntas "
                    + "no modifica las notas guardadas, pero los próximos intentos usarán las preguntas nuevas."));
        }
    }

    // ============================================================
    // EDITOR DE PREGUNTA Y OPCIONES
    // ============================================================

    private void configurarEditor() {

        enunciado.setWidthFull();
        enunciado.setMinHeight("90px");
        enunciado.setMaxLength(PreguntaService.MAX_ENUNCIADO);
        enunciado.setRequiredIndicatorVisible(true);

        contenedorOpciones.setPadding(false);
        contenedorOpciones.setSpacing(true);

        Span instruccion = new Span("Mínimo " + PreguntaService.MIN_OPCIONES
                + " opciones. Marca exactamente una como correcta.");
        instruccion.addClassName("sah-subtitulo");

        Button agregarOpcion = new Button("Agregar opción", VaadinIcon.PLUS.create(),
                e -> agregarFila("", false));
        agregarOpcion.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Button guardar = new Button("Guardar pregunta", e -> guardarPregunta());
        guardar.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Button cancelar = new Button("Cancelar", e -> limpiarEditor());

        editor.setPadding(true);
        editor.addClassName("sah-tarjeta");
        editor.add(tituloEditor, enunciado, instruccion, contenedorOpciones, agregarOpcion,
                new HorizontalLayout(guardar, cancelar));
    }

    private void limpiarEditor() {
        preguntaEnEdicion = null;
        tituloEditor.setText("Nueva pregunta");
        enunciado.clear();
        filas.clear();
        contenedorOpciones.removeAll();
        for (int i = 0; i < PreguntaService.MIN_OPCIONES; i++) {
            agregarFila("", false);
        }
    }

    private void editarPregunta(Pregunta pregunta) {
        preguntaEnEdicion = pregunta.getId();
        tituloEditor.setText("Editar pregunta " + pregunta.getOrden());
        enunciado.setValue(pregunta.getEnunciado());
        filas.clear();
        contenedorOpciones.removeAll();
        for (Opcion opcion : pregunta.getOpciones()) {
            agregarFila(opcion.getTexto(), Boolean.TRUE.equals(opcion.getEsCorrecta()));
        }
        enunciado.focus();
    }

    private void agregarFila(String texto, boolean correcta) {
        FilaOpcion fila = new FilaOpcion(texto, correcta);
        filas.add(fila);
        contenedorOpciones.add(fila);
        renumerarFilas();
    }

    private void quitarFila(FilaOpcion fila) {
        if (filas.size() <= PreguntaService.MIN_OPCIONES) {
            error("La pregunta debe tener al menos " + PreguntaService.MIN_OPCIONES + " opciones.");
            return;
        }
        filas.remove(fila);
        contenedorOpciones.remove(fila);
        renumerarFilas();
    }

    private void renumerarFilas() {
        for (int i = 0; i < filas.size(); i++) {
            filas.get(i).texto.setLabel("Opción " + (i + 1));
        }
    }

    /** Solo una opción correcta: al marcar una se desmarcan las demás. */
    private void marcarCorrecta(FilaOpcion elegida) {
        for (FilaOpcion fila : filas) {
            if (fila != elegida) {
                fila.correcta.setValue(false);
            }
        }
    }

    private void guardarPregunta() {

        List<OpcionDatos> opciones = filas.stream()
                .map(f -> new OpcionDatos(f.texto.getValue(), f.correcta.getValue()))
                .collect(Collectors.toList());

        try {
            preguntaService.guardarPregunta(evaluacion.getId(), preguntaEnEdicion, enunciado.getValue(), opciones);
            exito(preguntaEnEdicion == null ? "Pregunta creada." : "Pregunta actualizada.");
            limpiarEditor();
            actualizarTabla();
        } catch (IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    // ============================================================
    // TABLA DE PREGUNTAS
    // ============================================================

    private void configurarTabla() {

        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);

        grid.addColumn(Pregunta::getOrden).setHeader("#").setWidth("60px").setFlexGrow(0);
        grid.addColumn(Pregunta::getEnunciado).setHeader("Enunciado").setFlexGrow(3);
        grid.addColumn(p -> p.getOpciones().size()).setHeader("Opciones").setWidth("100px").setFlexGrow(0);
        grid.addColumn(p -> p.getOpciones().stream()
                        .filter(o -> Boolean.TRUE.equals(o.getEsCorrecta()))
                        .map(Opcion::getTexto)
                        .findFirst().orElse("— sin respuesta correcta —"))
                .setHeader("Respuesta correcta").setFlexGrow(2);

        grid.addComponentColumn(this::acciones).setHeader("Acciones").setWidth("250px").setFlexGrow(0);
    }

    private HorizontalLayout acciones(Pregunta pregunta) {

        Button subir = icono(VaadinIcon.ARROW_UP, "Subir", e -> mover(pregunta, -1));
        Button bajar = icono(VaadinIcon.ARROW_DOWN, "Bajar", e -> mover(pregunta, 1));
        Button editar = icono(VaadinIcon.EDIT, "Editar", e -> editarPregunta(pregunta));
        Button eliminar = icono(VaadinIcon.TRASH, "Eliminar", e -> confirmarEliminar(pregunta));
        eliminar.addThemeVariants(ButtonVariant.LUMO_ERROR);

        HorizontalLayout acciones = new HorizontalLayout(subir, bajar, editar, eliminar);
        acciones.setSpacing(false);
        acciones.setAlignItems(FlexComponent.Alignment.CENTER);
        return acciones;
    }

    private void mover(Pregunta pregunta, int direccion) {
        try {
            preguntaService.moverPregunta(pregunta.getId(), direccion);
            actualizarTabla();
        } catch (IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    private void confirmarEliminar(Pregunta pregunta) {
        ConfirmDialog dialogo = new ConfirmDialog();
        dialogo.setHeader("Eliminar pregunta " + pregunta.getOrden());
        dialogo.setText("Se eliminará la pregunta con sus opciones. Esta acción no se puede deshacer.");
        dialogo.setCancelable(true);
        dialogo.setCancelText("Cancelar");
        dialogo.setConfirmText("Eliminar");
        dialogo.setConfirmButtonTheme("error primary");
        dialogo.addConfirmListener(e -> {
            try {
                preguntaService.eliminarPregunta(pregunta.getId());
                if (pregunta.getId().equals(preguntaEnEdicion)) {
                    limpiarEditor();
                }
                exito("Pregunta eliminada.");
                actualizarTabla();
            } catch (IllegalArgumentException ex) {
                error(ex.getMessage());
            }
        });
        dialogo.open();
    }

    // ============================================================
    // AUXILIARES
    // ============================================================

    private static Button icono(VaadinIcon icono, String nombre,
                                com.vaadin.flow.component.ComponentEventListener<
                                        com.vaadin.flow.component.ClickEvent<Button>> accion) {
        Button boton = new Button(icono.create(), accion);
        boton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        boton.setAriaLabel(nombre);
        boton.setTooltipText(nombre);
        return boton;
    }

    private static Div aviso(String texto) {
        Div aviso = new Div(texto);
        aviso.addClassName("sah-aviso");
        aviso.getStyle().set("margin-bottom", "8px");
        return aviso;
    }

    private static void exito(String mensaje) {
        Notification.show(mensaje, 3000, Notification.Position.TOP_END)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    private static void error(String mensaje) {
        Notification.show(mensaje, 5000, Notification.Position.TOP_END)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
    }

    /** Fila del editor: texto de la opción, casilla "Correcta" y botón para quitarla. */
    private class FilaOpcion extends HorizontalLayout {

        private final TextField texto = new TextField();
        private final Checkbox correcta = new Checkbox("Correcta");

        FilaOpcion(String valor, boolean esCorrecta) {
            texto.setValue(valor == null ? "" : valor);
            texto.setMaxLength(PreguntaService.MAX_TEXTO_OPCION);
            texto.setWidth("520px");

            correcta.setValue(esCorrecta);
            correcta.addValueChangeListener(e -> {
                if (Boolean.TRUE.equals(e.getValue())) {
                    marcarCorrecta(this);
                }
            });

            Button quitar = icono(VaadinIcon.CLOSE_SMALL, "Quitar opción", e -> quitarFila(this));

            setAlignItems(Alignment.BASELINE);
            add(texto, correcta, quitar);
        }
    }
}
