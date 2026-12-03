package com.sah.views;

import com.sah.dto.ErrorFilaDTO;
import com.sah.dto.ResultadoCargaDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.model.Usuario;
import com.sah.notificacion.CorreoService;
import com.sah.service.CargaUsuariosCsvService;
import com.sah.service.UsuarioService;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AccessDeniedErrorRouter;
import com.vaadin.flow.server.streams.UploadHandler;
import com.vaadin.flow.spring.security.AuthenticationContext;

import jakarta.annotation.security.RolesAllowed;

import java.io.ByteArrayInputStream;
import java.time.format.DateTimeFormatter;

/**
 * Crear estudiantes: SOLO el administrador de empresa.
 *
 * Tres controles, todos en el servidor:
 * 1. @RolesAllowed("ADMIN_EMPRESA"): Vaadin no deja entrar a otro rol
 *    (ni al administrador del sistema), aunque escriba la URL; con
 *    @AccessDeniedErrorRouter responde 403 (AccesoDenegadoView).
 * 2. UsuarioService#registrarEstudiante vuelve a comprobar el rol en la
 *    base de datos antes de guardar.
 * 3. El formulario no tiene campos de rol ni de empresa: el rol siempre es
 *    estudiante y la empresa es la del administrador que inició sesión.
 */
@Route(value = "estudiantes", layout = MainLayout.class)
@PageTitle("Estudiantes | SAH")
@RolesAllowed("ADMIN_EMPRESA")
@AccessDeniedErrorRouter
public class EstudianteView extends VerticalLayout {

    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UsuarioService usuarioService;
    private final CargaUsuariosCsvService cargaUsuariosCsvService;
    private final CorreoService correoService;
    private final String correoSesion;

    // Sin campo de contraseña: el sistema genera una temporal, la envía por
    // correo y el estudiante crea la suya al primer ingreso
    private final TextField nombres = new TextField("Nombres");
    private final TextField apellidos = new TextField("Apellidos");
    private final EmailField correo = new EmailField("Correo electrónico");
    private final TextField empresa = new TextField("Empresa");

    private final Grid<Usuario> grid = new Grid<>(Usuario.class, false);

    public EstudianteView(
            UsuarioService usuarioService,
            CargaUsuariosCsvService cargaUsuariosCsvService,
            CorreoService correoService,
            AuthenticationContext sesion) {

        this.usuarioService = usuarioService;
        this.cargaUsuariosCsvService = cargaUsuariosCsvService;
        this.correoService = correoService;
        this.correoSesion = sesion.getPrincipalName().orElseThrow();

        addClassName("sah-vista");
        setWidthFull();
        setPadding(true);
        setSpacing(true);

        Usuario admin = usuarioService.buscarPorCorreo(correoSesion);

        H2 titulo = new H2("Estudiantes de mi empresa");

        if (admin.getEmpresa() == null) {
            add(titulo, new Paragraph(
                    "Tu cuenta no tiene una empresa asignada; no puedes crear estudiantes. "
                            + "Comunícate con el administrador del sistema."));
            return;
        }

        Paragraph descripcion = new Paragraph(
                "Los estudiantes que crees quedarán registrados en "
                        + admin.getEmpresa().getNombre()
                        + ". Cada uno recibe por correo una contraseña temporal y, "
                        + "al ingresar por primera vez, crea su contraseña personal.");
        descripcion.addClassName("sah-descripcion");

        add(titulo, descripcion, crearFormulario(admin.getEmpresa().getNombre()),
                crearPanelCargaCsv(), crearTabla());
        actualizarTabla();
    }

    /**
     * Carga masiva de estudiantes de SU empresa (mismo servicio que
     * POST /api/estudiantes/carga-csv). Cada estudiante recibe por correo
     * una contraseña temporal, que se guarda cifrada con BCrypt.
     */
    private VerticalLayout crearPanelCargaCsv() {

        Paragraph formato = new Paragraph(
                "Archivo .csv en UTF-8 (máximo " + CargaUsuariosCsvService.MAXIMO_FILAS
                        + " filas, 2 MB) con la cabecera nombres;apellidos;correo. "
                        + "Todos quedan como estudiantes de tu empresa y cada uno recibe "
                        + "por correo una contraseña temporal.");
        formato.addClassName("sah-descripcion");

        Span resumen = new Span();
        resumen.setVisible(false);

        Grid<ErrorFilaDTO> errores = new Grid<>(ErrorFilaDTO.class, false);
        errores.addColumn(ErrorFilaDTO::fila).setHeader("Línea").setAutoWidth(true);
        errores.addColumn(ErrorFilaDTO::correo).setHeader("Correo").setAutoWidth(true);
        errores.addColumn(ErrorFilaDTO::mensaje).setHeader("Motivo").setFlexGrow(1);
        errores.setAllRowsVisible(true);
        errores.setVisible(false);

        Upload upload = new Upload(UploadHandler.inMemory((metadata, datos) -> {
            try {
                ResultadoCargaDTO resultado = cargaUsuariosCsvService.cargarEstudiantes(
                        metadata.fileName(), new ByteArrayInputStream(datos), correoSesion);

                resumen.setText("Filas leídas: " + resultado.totalFilas()
                        + " · Registrados: " + resultado.creados()
                        + " · Rechazados: " + resultado.rechazados());
                resumen.setVisible(true);
                errores.setItems(resultado.errores());
                errores.setVisible(!resultado.errores().isEmpty());

                Notification aviso = Notification.show(
                        resultado.creados() + " estudiante(s) registrado(s).");
                aviso.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                actualizarTabla();

            } catch (IllegalArgumentException | AccesoDenegadoException ex) {
                resumen.setVisible(false);
                errores.setVisible(false);
                mostrarError(ex.getMessage());
            }
        }));
        upload.setAcceptedFileExtensions(".csv");
        upload.setI18n(TextosCargaCsv.espanol());
        upload.setMaxFiles(1);
        upload.setMaxFileSize(2 * 1024 * 1024);
        upload.addFileRejectedListener(evento -> mostrarError(evento.getErrorMessage()));

        VerticalLayout panel = new VerticalLayout(
                new H3("Carga masiva (CSV)"), formato, upload, resumen, errores);
        panel.addClassName("sah-panel");
        panel.setWidthFull();
        return panel;
    }

    private VerticalLayout crearFormulario(String nombreEmpresa) {

        nombres.setRequired(true);
        nombres.setMaxLength(100);
        nombres.setAutocomplete(Autocomplete.GIVEN_NAME);

        apellidos.setRequired(true);
        apellidos.setMaxLength(100);
        apellidos.setAutocomplete(Autocomplete.FAMILY_NAME);

        correo.setRequired(true);
        correo.setMaxLength(150);
        correo.setErrorMessage("Escribe un correo válido.");
        correo.setHelperText("Aquí le llegará su contraseña temporal.");

        // Solo informativo: la empresa la asigna el servidor
        empresa.setValue(nombreEmpresa);
        empresa.setReadOnly(true);
        empresa.setHelperText("Se asigna automáticamente: la de tu cuenta.");

        FormLayout formulario = new FormLayout(nombres, apellidos, correo, empresa);
        // Una columna en celular, dos desde 600 px
        formulario.setResponsiveSteps(
                new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("600px", 2));
        formulario.setMaxWidth("850px");

        Button crear = new Button("Crear estudiante", evento -> crearEstudiante());
        crear.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        crear.addClickShortcut(Key.ENTER);
        crear.addClassName("sah-boton-principal");

        H3 subtitulo = new H3("Nuevo estudiante");

        VerticalLayout panel = new VerticalLayout(subtitulo, formulario, crear);
        panel.addClassName("sah-panel");
        panel.setWidthFull();
        return panel;
    }

    private VerticalLayout crearTabla() {

        grid.addColumn(u -> u.getNombres() + " " + u.getApellidos())
                .setHeader("Estudiante").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(Usuario::getCorreo).setHeader("Correo").setAutoWidth(true);
        grid.addColumn(u -> "activo".equals(u.getEstado()) ? "Activo" : "Inactivo")
                .setHeader("Estado").setAutoWidth(true);
        grid.addColumn(u -> u.getFechaRegistro() == null ? "—" : u.getFechaRegistro().format(FORMATO_FECHA))
                .setHeader("Registro").setAutoWidth(true);
        grid.setAllRowsVisible(true);
        grid.setWidthFull();
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES);

        VerticalLayout seccion = new VerticalLayout(new H3("Estudiantes registrados"), grid);
        seccion.setPadding(false);
        seccion.setWidthFull();
        return seccion;
    }

    private void crearEstudiante() {

        if (nombres.isEmpty() || apellidos.isEmpty() || correo.isEmpty()
                || correo.isInvalid()) {
            mostrarError("Completa todos los campos con datos válidos.");
            return;
        }

        Usuario datos = new Usuario();
        datos.setNombres(nombres.getValue());
        datos.setApellidos(apellidos.getValue());
        datos.setCorreo(correo.getValue());

        UsuarioService.CuentaNueva cuenta;
        try {
            // Sin contraseña: el servicio genera la temporal y envía el correo
            cuenta = usuarioService.crearEstudiante(datos, null, correoSesion);
        } catch (IllegalArgumentException | AccesoDenegadoException ex) {
            // Datos no válidos, correo repetido o permiso negado
            mostrarError(ex.getMessage());
            return;
        }

        DialogoClaveTemporal.mostrar(cuenta, correoService.estaHabilitado());

        // Formulario limpio para el siguiente estudiante, sin marcar los
        // campos vacíos como error
        nombres.clear();
        apellidos.clear();
        correo.clear();
        nombres.setInvalid(false);
        apellidos.setInvalid(false);
        correo.setInvalid(false);
        actualizarTabla();
    }

    private void actualizarTabla() {
        grid.setItems(usuarioService.listarEstudiantesDeMiEmpresa(correoSesion));
    }

    private static void mostrarError(String mensaje) {
        Notification aviso = Notification.show(mensaje, 5000, Notification.Position.MIDDLE);
        aviso.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
