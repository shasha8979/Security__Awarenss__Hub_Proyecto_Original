package com.sah.config;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.Viewport;
import com.vaadin.flow.theme.lumo.Lumo;

/**
 * Tema visual de la interfaz Vaadin.
 *
 * - Lumo: tema base de Vaadin (componentes).
 * - styles/sah.css: colores SAH (negro y verde) y diseño responsive.
 *   El archivo está en frontend/Interface_Administrador/css/sah.css y
 *   Maven lo copia a /styles/ al compilar (pom.xml).
 * - Esquema oscuro para toda la aplicación.
 * - @Viewport: cada página incluye
 *   <meta name="viewport" content="width=device-width, initial-scale=1">
 *   para que el celular use su ancho real y no simule una pantalla de PC.
 *
 * Solo puede existir una clase AppShellConfigurator en el proyecto.
 */
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet("styles/sah.css")
@ColorScheme(ColorScheme.Value.DARK)
@Viewport("width=device-width, initial-scale=1")
public class TemaAplicacion implements AppShellConfigurator {
}
