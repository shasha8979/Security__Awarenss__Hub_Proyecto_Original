package com.sah.views;

import com.sah.model.Usuario;
import com.sah.service.UsuarioService.CuentaNueva;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

/**
 * Aviso a quien acaba de crear una cuenta sin escribir contraseña: la
 * plataforma generó una temporal y la envió por correo. Se muestra UNA
 * sola vez, para entregarla en persona si el correo no llega o está
 * desactivado (MAIL_ENABLED=false). Al primer ingreso la persona crea su
 * contraseña personal (CambiarClaveView) y la temporal deja de servir.
 */
final class DialogoClaveTemporal {

    private DialogoClaveTemporal() {
    }

    static void mostrar(CuentaNueva cuenta, boolean correoHabilitado) {

        Usuario usuario = cuenta.usuario();

        Dialog dialogo = new Dialog();
        dialogo.setHeaderTitle("Cuenta creada");
        dialogo.setWidth("460px");
        dialogo.setMaxWidth("100%");

        Paragraph quien = new Paragraph(usuario.getNombres() + " " + usuario.getApellidos()
                + " · " + usuario.getCorreo());
        quien.getStyle().set("margin-top", "0").set("font-weight", "600");

        Paragraph envio = new Paragraph(correoHabilitado
                ? "Le enviamos un correo de bienvenida con su contraseña temporal. "
                        + "Si no le llega, entrégasela tú:"
                : "El envío de correos está desactivado (MAIL_ENABLED=false), así que "
                        + "no le llegará el correo. Entrégale tú esta contraseña temporal:");

        Span clave = new Span(cuenta.claveTemporal());
        clave.getStyle()
                .set("display", "block")
                .set("font-family", "monospace")
                .set("font-size", "22px")
                .set("letter-spacing", "2px")
                .set("text-align", "center")
                .set("padding", "12px")
                .set("border", "1px dashed var(--sah-borde-verde)")
                .set("border-radius", "8px")
                .set("color", "var(--sah-verde)");

        Paragraph despues = new Paragraph(
                "Al ingresar por primera vez deberá crear su contraseña personal. "
                        + "Esta contraseña temporal no se volverá a mostrar.");
        despues.getStyle()
                .set("font-size", "13px")
                .set("color", "var(--lumo-secondary-text-color)");

        Button entendido = new Button("Entendido", evento -> dialogo.close());
        entendido.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        VerticalLayout contenido = new VerticalLayout(quien, envio, clave, despues);
        contenido.setPadding(false);
        dialogo.add(contenido);
        dialogo.getFooter().add(entendido);
        dialogo.open();
    }
}
