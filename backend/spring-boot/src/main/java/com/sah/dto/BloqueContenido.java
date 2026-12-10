package com.sah.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Un bloque del contenido de una lección, ya interpretado para la vista.
 *
 * Formato del texto guardado (ver database/security_awareness_hub.sql, sección 5D):
 * bloques separados por una línea en blanco; "# " subtítulo, "- " lista,
 * "> " recuadro destacado, "! " recuadro de ejemplo; lo demás es párrafo.
 *
 * Las líneas se entregan sin el prefijo y la vista las muestra con
 * th:text: el contenido nunca se interpreta como HTML.
 *
 * @param tipo parrafo, subtitulo, lista, consejo o ejemplo
 */
public record BloqueContenido(String tipo, List<String> lineas) {

    public static List<BloqueContenido> desde(String contenido) {

        List<BloqueContenido> bloques = new ArrayList<>();
        if (contenido == null || contenido.isBlank()) {
            return bloques;
        }

        for (String bloque : contenido.replace("\r\n", "\n").split("\n\\s*\n")) {

            List<String> lineas = bloque.strip().lines()
                    .map(String::strip)
                    .filter(linea -> !linea.isEmpty())
                    .toList();

            if (lineas.isEmpty()) {
                continue;
            }

            String tipo = tipoDe(lineas.get(0));

            if (tipo.equals("parrafo")) {
                bloques.add(new BloqueContenido(tipo, List.of(String.join(" ", lineas))));
            } else {
                bloques.add(new BloqueContenido(tipo, lineas.stream()
                        .map(BloqueContenido::sinPrefijo)
                        .toList()));
            }
        }
        return bloques;
    }

    private static String tipoDe(String linea) {
        if (linea.startsWith("# ")) return "subtitulo";
        if (linea.startsWith("- ")) return "lista";
        if (linea.startsWith("> ")) return "consejo";
        if (linea.startsWith("! ")) return "ejemplo";
        return "parrafo";
    }

    private static String sinPrefijo(String linea) {
        return linea.length() >= 2 && "#->!".indexOf(linea.charAt(0)) >= 0 && linea.charAt(1) == ' '
                ? linea.substring(2).strip()
                : linea;
    }
}
