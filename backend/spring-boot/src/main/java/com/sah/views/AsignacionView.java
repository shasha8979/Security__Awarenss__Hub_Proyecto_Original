
package com.sah.views;

import com.sah.model.Asignacion;
import com.sah.model.Usuario;
import com.sah.model.Curso;
import com.sah.model.Evaluacion;


import com.sah.service.AsignacionService;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import com.vaadin.flow.server.auth.AccessDeniedErrorRouter;

import jakarta.annotation.security.RolesAllowed;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Route(value = "asignaciones", layout = MainLayout.class)
@PageTitle("Asignaciones | Security Awareness Hub")
// El estudiante consulta lo suyo en "mis-capacitaciones"; aqui no asigna.
@RolesAllowed({"ADMIN", "ADMIN_EMPRESA"})
@AccessDeniedErrorRouter
public class AsignacionView extends VerticalLayout {

    // Solo servicios: las reglas (qué estudiantes ve cada rol, qué cursos
    // y evaluaciones se pueden asignar) están en AsignacionService
    private final AsignacionService asignacionService;

    private final Grid<Asignacion> tabla =
            new Grid<>(Asignacion.class, false);

    private final ComboBox<Usuario> empleado =
            new ComboBox<>("Seleccionar estudiante");

    private final ComboBox<Asignacion.Tipo> tipo =
            new ComboBox<>("Tipo de asignación");

    private final ComboBox<Curso> curso =
            new ComboBox<>("Seleccionar curso");

    private final ComboBox<Evaluacion> evaluacion =
            new ComboBox<>("Seleccionar evaluación");

    private final ComboBox<Asignacion.Estado> filtroEstado =
            new ComboBox<>("Filtrar por estado");

    private final ComboBox<Asignacion.Tipo> filtroTipo =
            new ComboBox<>("Filtrar por tipo");

    private final VerticalLayout formulario =
            new VerticalLayout();

    public AsignacionView(AsignacionService asignacionService) {

        this.asignacionService = asignacionService;

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        formulario.setPadding(true);
        formulario.setSpacing(true);
        formulario.setWidthFull();

        add(
                crearEncabezado(),
                formulario,
                crearFiltros(),
                tabla
        );

        crearFormulario();
        configurarTabla();
        actualizarTabla();
    }

    // ENCABEZADO

    private HorizontalLayout crearEncabezado() {

        H2 titulo = new H2("Gestión de asignaciones");

        Span descripcion = new Span(
                "Administra los cursos y evaluaciones asignados "
                        + "a los estudiantes. Cuando un estudiante completa "
                        + "una evaluación, regístrale su nota con \"Calificar\"."
        );

        descripcion.getStyle()
                .set("color", "var(--lumo-secondary-text-color)")
                .set("font-size", "14px");

        VerticalLayout informacion =
                new VerticalLayout(titulo, descripcion);

        informacion.setPadding(false);
        informacion.setSpacing(false);

        Button actualizar = new Button(
                "Actualizar",
                event -> actualizarTabla()
        );

        actualizar.getStyle()
                .set("background", "var(--lumo-primary-color)")
                .set("color", "var(--lumo-primary-contrast-color)");

        HorizontalLayout encabezado =
                new HorizontalLayout(informacion, actualizar);

        encabezado.setWidthFull();
        encabezado.setAlignItems(Alignment.CENTER);
        encabezado.expand(informacion);

        return encabezado;
    }

    // FORMULARIO DE ASIGNACION

    private void crearFormulario() {

        H2 tituloFormulario = new H2("Nueva asignación");

        tituloFormulario.getStyle()
                .set("font-size", "20px")
                .set("color", "var(--lumo-primary-text-color)");

        cargarEmpleados();

        empleado.setItemLabelGenerator(usuario ->
                usuario.getNombres() + " " + usuario.getApellidos()
        );

        empleado.setPlaceholder("Selecciona un estudiante");
        empleado.setWidthFull();

        tipo.setItems(Asignacion.Tipo.values());
        tipo.setPlaceholder("Selecciona el tipo");
        tipo.setWidthFull();

        curso.setItems(asignacionService.cursosAsignables());

        curso.setItemLabelGenerator(Curso::getTitulo);
        curso.setPlaceholder("Selecciona un curso");
        curso.setWidthFull();

        evaluacion.setItems(asignacionService.evaluacionesAsignables());

        evaluacion.setItemLabelGenerator(Evaluacion::getTitulo);
        evaluacion.setPlaceholder("Selecciona una evaluación");
        evaluacion.setWidthFull();

        curso.setVisible(false);
        evaluacion.setVisible(false);

        tipo.addValueChangeListener(event -> {

            Asignacion.Tipo seleccionado = event.getValue();

            curso.clear();
            evaluacion.clear();

            curso.setVisible(
                    seleccionado == Asignacion.Tipo.curso
            );

            evaluacion.setVisible(
                    seleccionado == Asignacion.Tipo.evaluacion
            );
        });

        Button guardar = new Button(
                "Guardar asignación",
                event -> guardarAsignacion()
        );

        guardar.getStyle()
                .set("background", "var(--lumo-primary-color)")
                .set("color", "var(--lumo-primary-contrast-color)");

        HorizontalLayout campos = new HorizontalLayout(
                empleado,
                tipo,
                curso,
                evaluacion
        );

        campos.setWidthFull();
        campos.setAlignItems(Alignment.END);
        campos.getStyle().set("flex-wrap", "wrap");

        campos.setFlexGrow(1, empleado);
        campos.setFlexGrow(1, tipo);
        campos.setFlexGrow(1, curso);
        campos.setFlexGrow(1, evaluacion);

        formulario.add(
                tituloFormulario,
                campos,
                guardar
        );

        formulario.getStyle()
                .set("background", "var(--sah-superficie)")
                .set("border", "1px solid var(--sah-borde)")
                .set("border-radius", "10px")
                .set("padding", "20px");

        Authentication autenticacion =
                SecurityContextHolder.getContext().getAuthentication();

        boolean puedeGestionar = false;

        if (autenticacion != null
                && autenticacion.isAuthenticated()) {

            puedeGestionar = autenticacion.getAuthorities().stream()
                    .anyMatch(authority -> {

                        String autoridad = authority.getAuthority();

                        return "ROLE_ADMIN".equalsIgnoreCase(autoridad)
                                || "ROLE_ADMIN_EMPRESA".equalsIgnoreCase(
                                        autoridad
                                )
                                || "ADMIN".equalsIgnoreCase(autoridad)
                                || "ADMIN_EMPRESA".equalsIgnoreCase(
                                        autoridad
                                );
                    });
        }

        formulario.setVisible(puedeGestionar);
    }

    // CARGAR ESTUDIANTES SEGUN EL ROL

    private void cargarEmpleados() {
        // El servicio decide según el rol: el admin ve todos los estudiantes
        // activos y el admin de empresa solo los de su empresa
        empleado.setItems(asignacionService.estudiantesAsignables());
    }

    // GUARDAR ASIGNACION

    private void guardarAsignacion() {

        if (empleado.isEmpty() || tipo.isEmpty()) {
            mostrarNotificacion(
                    "Debes seleccionar un estudiante y un tipo "
                            + "de asignación.",
                    true
            );
            return;
        }

        Integer usuarioId = empleado.getValue().getId();

        Integer cursoId = null;
        Integer evaluacionId = null;

        if (tipo.getValue() == Asignacion.Tipo.curso) {

            if (curso.isEmpty()) {
                mostrarNotificacion(
                        "Debes seleccionar un curso.",
                        true
                );
                return;
            }

            cursoId = curso.getValue().getId();
        }

        if (tipo.getValue() == Asignacion.Tipo.evaluacion) {

            if (evaluacion.isEmpty()) {
                mostrarNotificacion(
                        "Debes seleccionar una evaluación.",
                        true
                );
                return;
            }

            evaluacionId = evaluacion.getValue().getId();
        }

        try {

            asignacionService.crearAsignacion(
                    usuarioId,
                    cursoId,
                    evaluacionId,
                    tipo.getValue()
            );

            mostrarNotificacion(
                    "La asignación se creó correctamente.",
                    false
            );

            empleado.clear();
            tipo.clear();
            curso.clear();
            evaluacion.clear();

            curso.setVisible(false);
            evaluacion.setVisible(false);

            actualizarTabla();

        } catch (Exception e) {

            mostrarNotificacion(
                    "No se pudo crear la asignación: "
                            + e.getMessage(),
                    true
            );
        }
    }

    // FILTROS

    private HorizontalLayout crearFiltros() {

        filtroEstado.setItems(Asignacion.Estado.values());
        filtroEstado.setPlaceholder("Todos los estados");
        filtroEstado.setClearButtonVisible(true);

        filtroTipo.setItems(Asignacion.Tipo.values());
        filtroTipo.setPlaceholder("Todos los tipos");
        filtroTipo.setClearButtonVisible(true);

        Button buscar = new Button(
                "Aplicar filtros",
                event -> aplicarFiltros()
        );

        Button limpiar = new Button(
                "Limpiar",
                event -> {

                    filtroEstado.clear();
                    filtroTipo.clear();

                    actualizarTabla();
                }
        );

        filtroEstado.addValueChangeListener(
                event -> aplicarFiltros()
        );

        filtroTipo.addValueChangeListener(
                event -> aplicarFiltros()
        );

        HorizontalLayout filtros = new HorizontalLayout(
                filtroEstado,
                filtroTipo,
                buscar,
                limpiar
        );

        filtros.setAlignItems(Alignment.END);
        filtros.getStyle().set("flex-wrap", "wrap");

        return filtros;
    }

    // CONFIGURAR TABLA

    private void configurarTabla() {

        tabla.addColumn(Asignacion::getId)
                .setHeader("ID")
                .setAutoWidth(true)
                .setFlexGrow(0);

        tabla.addColumn(asignacion -> {

            Usuario usuario = asignacion.getUsuario();

            return usuario != null
                    ? usuario.getNombres() + " " + usuario.getApellidos()
                    : "Sin estudiante";

        }).setHeader("Estudiante").setWidth("140px").setFlexGrow(1);

        tabla.addColumn(asignacion -> {

            if (asignacion.getTipo() == Asignacion.Tipo.curso) {

                return asignacion.getCurso() != null
                        ? asignacion.getCurso().getTitulo()
                        : "Curso no disponible";
            }

            if (asignacion.getTipo() == Asignacion.Tipo.evaluacion) {

                return asignacion.getEvaluacion() != null
                        ? asignacion.getEvaluacion().getTitulo()
                        : "Evaluación no disponible";
            }

            return "Sin contenido";

        }).setHeader("Contenido asignado").setWidth("220px").setFlexGrow(3);

        tabla.addColumn(asignacion ->
                        asignacion.getTipo() != null
                                ? asignacion.getTipo().name()
                                : "Sin tipo"
                )
                .setHeader("Tipo").setAutoWidth(true).setFlexGrow(0);

        tabla.addColumn(asignacion ->
                        asignacion.getFechaAsignacion() != null
                                ? asignacion.getFechaAsignacion().format(
                                        DateTimeFormatter.ofPattern(
                                                "dd/MM/yyyy HH:mm"
                                        )
                                )
                                : "Sin fecha"
                )
                .setHeader("Fecha de asignación").setWidth("120px").setFlexGrow(0);

        tabla.addColumn(asignacion ->
                        asignacion.getEstado() != null
                                ? asignacion.getEstado().name()
                                : "Sin estado"
                )
                .setHeader("Estado").setAutoWidth(true).setFlexGrow(0);

        tabla.addColumn(this::textoCalificacion)
                .setHeader("Calificación")
                .setAutoWidth(true);

        // Solo las evaluaciones completadas se califican
        tabla.addComponentColumn(asignacion -> {
                    if (asignacion.getTipo() != Asignacion.Tipo.evaluacion
                            || asignacion.getEstado() != Asignacion.Estado.completado) {
                        return new Span();
                    }
                    Button calificar = new Button(
                            asignacion.getCalificacion() == null ? "Calificar" : "Cambiar nota",
                            event -> abrirDialogoCalificacion(asignacion));
                    if (asignacion.getCalificacion() == null) {
                        calificar.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                    }
                    return calificar;
                })
                .setHeader("Acciones")
                .setAutoWidth(true);

        tabla.setWidthFull();
        tabla.setAllRowsVisible(true);
        // Nombres y títulos completos en varias líneas en vez de "Laura Martí…"
        tabla.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
    }

    private String textoCalificacion(Asignacion asignacion) {

        if (asignacion.getTipo() != Asignacion.Tipo.evaluacion) {
            return "No aplica";
        }
        if (asignacion.getCalificacion() == null) {
            return asignacion.getEstado() == Asignacion.Estado.completado
                    ? "Sin calificar"
                    : "—";
        }
        return asignacion.getCalificacion() + " · "
                + (Boolean.TRUE.equals(asignacion.aprobo()) ? "Aprobada" : "Reprobada");
    }

    // CALIFICAR UNA EVALUACION

    private void abrirDialogoCalificacion(Asignacion asignacion) {

        Usuario estudiante = asignacion.getUsuario();
        Evaluacion evaluacionAsignada = asignacion.getEvaluacion();

        Dialog dialogo = new Dialog();
        dialogo.setHeaderTitle("Calificar evaluación");
        dialogo.setWidth("420px");
        dialogo.setMaxWidth("100%");

        Paragraph detalle = new Paragraph(
                estudiante.getNombres() + " " + estudiante.getApellidos()
                        + " · " + evaluacionAsignada.getTitulo()
                        + ". Aprueba con " + evaluacionAsignada.getPorcentajeAprobacion()
                        + " o más.");
        detalle.getStyle().set("margin-top", "0");

        IntegerField nota = new IntegerField("Calificación (0 a 100)");
        nota.setMin(0);
        nota.setMax(100);
        nota.setStepButtonsVisible(true);
        nota.setRequiredIndicatorVisible(true);
        nota.setWidthFull();
        nota.setValue(asignacion.getCalificacion());

        Button guardar = new Button("Guardar calificación", event -> {
            Integer valor = nota.getValue();
            if (valor == null || valor < 0 || valor > 100) {
                nota.setInvalid(true);
                nota.setErrorMessage("Escribe un número entero entre 0 y 100.");
                return;
            }
            try {
                Asignacion calificada = asignacionService.calificar(asignacion.getId(), valor);
                mostrarNotificacion("Calificación guardada: " + valor + " ("
                        + (Boolean.TRUE.equals(calificada.aprobo()) ? "aprobada" : "reprobada")
                        + ").", false);
                dialogo.close();
                aplicarFiltros();
            } catch (RuntimeException ex) {
                mostrarNotificacion(ex.getMessage(), true);
            }
        });
        guardar.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Button cancelar = new Button("Cancelar", event -> dialogo.close());

        dialogo.add(new VerticalLayout(detalle, nota));
        dialogo.getFooter().add(cancelar, guardar);
        dialogo.open();
        nota.focus();
    }

    // ACTUALIZAR TABLA

    private void actualizarTabla() {

        try {

            List<Asignacion> asignaciones =
                    asignacionService.listarAsignaciones();

            tabla.setItems(asignaciones);

        } catch (Exception e) {

            tabla.setItems(new ArrayList<>());

            mostrarNotificacion(
                    "No fue posible cargar las asignaciones: "
                            + e.getMessage(),
                    true
            );
        }
    }

    // APLICAR FILTROS

    private void aplicarFiltros() {

        try {

            // null en un filtro = todos
            tabla.setItems(asignacionService.listarAsignaciones(
                    filtroEstado.getValue(), filtroTipo.getValue()));

        } catch (Exception e) {

            mostrarNotificacion(
                    "No se pudieron aplicar los filtros: "
                            + e.getMessage(),
                    true
            );
        }
    }

    // NOTIFICACIONES

    private void mostrarNotificacion(
            String mensaje,
            boolean error) {

        Notification notificacion =
                Notification.show(
                        mensaje,
                        4000,
                        Notification.Position.MIDDLE
                );

        if (error) {
            notificacion.addThemeVariants(
                    NotificationVariant.LUMO_ERROR
            );
        } else {
            notificacion.addThemeVariants(
                    NotificationVariant.LUMO_SUCCESS
            );
        }
    }
}
