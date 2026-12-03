package com.sah.views;

import com.sah.service.UsuarioService;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;

import jakarta.annotation.security.PermitAll;

/**
 * Primer ingreso con la contraseña temporal que llegó por correo: la
 * persona crea su contraseña personal antes de usar la plataforma.
 *
 * MainLayout envía aquí a quien tenga la cuenta marcada
 * (Usuario#debeCambiarClave) cualquiera que sea la página que pida, y la
 * API REST le responde 403 hasta que la cambie (SecurityConfig).
 * No usa MainLayout: así no hay menú para saltarse este paso.
 */
@Route("cambiar-clave")
@PageTitle("Crea tu contraseña | Security Awareness Hub")
@PermitAll
public class CambiarClaveView extends VerticalLayout implements BeforeEnterObserver {

    private final UsuarioService usuarioService;
    private final String correoSesion;

    private final PasswordField nueva = new PasswordField("Nueva contraseña");
    private final PasswordField confirmacion = new PasswordField("Repite la contraseña");

    public CambiarClaveView(UsuarioService usuarioService,
                            AuthenticationContext authenticationContext) {

        this.usuarioService = usuarioService;
        this.correoSesion = authenticationContext.getPrincipalName().orElse("");

        H1 logo = new H1("SAH");
        logo.getStyle()
                .set("font-size", "44px")
                .set("font-weight", "800")
                .set("letter-spacing", "2px")
                .set("color", "var(--sah-verde)")
                .set("margin", "0");

        H2 titulo = new H2("Crea tu contraseña personal");
        titulo.getStyle().set("margin", "0");

        Paragraph explicacion = new Paragraph(
                "Ingresaste con una contraseña temporal. Para proteger tu cuenta, "
                        + "crea ahora una contraseña que solo tú conozcas. "
                        + "Desde ese momento la temporal deja de funcionar.");
        explicacion.addClassName("sah-descripcion");

        Paragraph cuenta = new Paragraph("Cuenta: " + correoSesion);
        cuenta.getStyle()
                .set("font-size", "13px")
                .set("color", "var(--lumo-secondary-text-color)")
                .set("margin", "0");

        nueva.setMinLength(8);
        nueva.setMaxLength(72);
        nueva.setRequired(true);
        nueva.setHelperText("Mínimo 8 caracteres. Mezcla letras, números y símbolos.");
        nueva.setValueChangeMode(ValueChangeMode.EAGER);
        nueva.setWidthFull();

        confirmacion.setRequired(true);
        confirmacion.setValueChangeMode(ValueChangeMode.EAGER);
        confirmacion.setWidthFull();

        Button guardar = new Button("Guardar y continuar", evento -> guardar());
        guardar.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        guardar.addClickShortcut(Key.ENTER);
        guardar.setWidthFull();

        Button salir = new Button("Cerrar sesión", evento -> authenticationContext.logout());
        salir.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div tarjeta = new Div(titulo, cuenta, explicacion, nueva, confirmacion, guardar, salir);
        tarjeta.addClassName("sah-panel");
        tarjeta.getStyle()
                .set("display", "flex")
                .set("flex-direction", "column")
                .set("gap", "12px")
                .set("padding", "24px")
                .set("width", "100%")
                .set("max-width", "420px")
                .set("box-sizing", "border-box");

        setSizeFull();
        setAlignItems(Alignment.CENTER);
        setJustifyContentMode(JustifyContentMode.CENTER);
        getStyle().set("background",
                "radial-gradient(circle at top, rgba(67, 229, 138, 0.08), transparent 55%), "
                        + "var(--sah-fondo)");

        add(logo, tarjeta);
    }

    /** Quien ya tiene su contraseña personal no necesita esta página. */
    @Override
    public void beforeEnter(BeforeEnterEvent evento) {
        if (!usuarioService.debeCambiarClave(correoSesion)) {
            evento.forwardTo(MainView.class);
        }
    }

    private void guardar() {
        try {
            usuarioService.cambiarMiClave(correoSesion, nueva.getValue(), confirmacion.getValue());
        } catch (IllegalArgumentException ex) {
            Notification aviso = Notification.show(ex.getMessage(), 5000, Notification.Position.MIDDLE);
            aviso.addThemeVariants(NotificationVariant.LUMO_ERROR);
            return;
        }

        Notification aviso = Notification.show("¡Listo! Tu contraseña personal quedó guardada.");
        aviso.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        getUI().ifPresent(ui -> ui.navigate(MainView.class));
    }
}
