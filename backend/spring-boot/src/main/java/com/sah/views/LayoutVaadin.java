package com.sah.views;

import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.RouterLink;

/**
 * Plantilla de las pantallas Vaadin del módulo de evaluaciones, resultados
 * y reportes: barra superior y menú lateral.
 *
 * El resto de la administración son páginas Thymeleaf; el menú enlaza a
 * ellas con enlaces normales (router-ignore), así el administrador pasa
 * de unas a otras sin volver a iniciar sesión.
 *
 * La seguridad no depende de este menú: VaadinSecurityConfig exige
 * ROLE_ADMIN en todas las rutas /vaadin/**.
 */
public class LayoutVaadin extends AppLayout {

    public LayoutVaadin() {

        DrawerToggle botonMenu = new DrawerToggle();
        botonMenu.setAriaLabel("Mostrar u ocultar el menú");

        H1 logo = new H1("SAH");
        logo.getStyle()
                .set("font-size", "22px")
                .set("font-weight", "800")
                .set("color", "var(--lumo-primary-text-color)")
                .set("margin", "0 12px 0 0");

        Span subtitulo = new Span("Evaluaciones, resultados y reportes");
        subtitulo.getStyle().set("color", "var(--lumo-secondary-text-color)").set("font-size", "14px");

        addToNavbar(botonMenu, logo, subtitulo);

        Div menu = new Div();
        menu.addClassName("sah-menu");
        menu.getStyle().set("padding", "8px");

        menu.add(titulo("ADMINISTRACIÓN"));
        menu.add(enlaceThymeleaf("Panel", "/panel"));
        menu.add(enlaceThymeleaf("Cursos", "/cursos"));
        menu.add(enlaceThymeleaf("Evaluaciones", "/evaluaciones"));
        menu.add(enlaceThymeleaf("Asignaciones", "/asignaciones"));
        menu.add(enlaceThymeleaf("Reportes generales", "/reportes"));

        menu.add(titulo("EVALUACIONES"));
        menu.add(new RouterLink("Preguntas y opciones", PreguntasView.class));
        menu.add(new RouterLink("Resultados", ResultadosView.class));
        menu.add(new RouterLink("Estadísticas", EstadisticasView.class));

        addToDrawer(menu);
        setPrimarySection(Section.DRAWER);
    }

    private static Div titulo(String texto) {
        Div titulo = new Div(texto);
        titulo.addClassName("sah-menu-titulo");
        return titulo;
    }

    /** Enlace a una página Thymeleaf: lo atiende el servidor, no el router de Vaadin. */
    private static Anchor enlaceThymeleaf(String texto, String ruta) {
        Anchor enlace = new Anchor(ruta, texto);
        enlace.setRouterIgnore(true);
        return enlace;
    }
}
