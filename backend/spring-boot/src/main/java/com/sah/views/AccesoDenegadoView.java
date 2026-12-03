package com.sah.views;

import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.AccessDeniedException;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.ErrorParameter;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.ParentLayout;
import com.vaadin.flow.router.RouterLink;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Página 403 (en español) cuando un usuario con sesión intenta abrir una
 * vista que su rol no permite, por ejemplo el administrador del sistema
 * en /estudiantes. La usan las vistas marcadas con @AccessDeniedErrorRouter.
 */
@ParentLayout(MainLayout.class)
public class AccesoDenegadoView extends VerticalLayout
        implements HasErrorParameter<AccessDeniedException> {

    public AccesoDenegadoView() {
        addClassName("sah-vista");
        setPadding(true);
        add(
                new H2("No tienes permiso para ver esta página"),
                new Paragraph("Tu rol no tiene acceso a esta sección. "
                        + "La restricción se aplica en el servidor."),
                new RouterLink("Volver al inicio", MainView.class)
        );
    }

    @Override
    public int setErrorParameter(BeforeEnterEvent evento,
                                 ErrorParameter<AccessDeniedException> parametro) {
        return HttpServletResponse.SC_FORBIDDEN;
    }
}
