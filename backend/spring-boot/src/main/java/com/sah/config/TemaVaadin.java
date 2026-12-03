package com.sah.config;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.theme.lumo.Lumo;

/**
 * Tema de las pantallas Vaadin: Lumo (tema base de Vaadin) en modo oscuro
 * con los colores negro y verde de SAH.
 *
 * Los colores están en src/main/resources/META-INF/resources/styles/sah-vaadin.css
 * y salen de la misma paleta que frontend/Interface_Administrador/css/dashboard.css.
 *
 * Solo puede existir una clase AppShellConfigurator en el proyecto.
 */
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet("context://styles/sah-vaadin.css")
@ColorScheme(ColorScheme.Value.DARK)
public class TemaVaadin implements AppShellConfigurator {
}
