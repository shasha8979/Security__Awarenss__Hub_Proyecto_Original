package com.sah.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloqueContenidoTest {

    @Test
    @DisplayName("Interpreta párrafos, subtítulos, listas, consejos y ejemplos")
    void interpretaFormato() {
        String texto = """
                Primer párrafo
                en dos líneas.

                # Señales

                - Uno
                - Dos

                > Detente y verifica.

                ! De: soporte@falso.com
                ! Asunto: Urgente
                """;

        List<BloqueContenido> bloques = BloqueContenido.desde(texto.replace("\n", "\r\n"));

        assertEquals(5, bloques.size());
        assertEquals(new BloqueContenido("parrafo", List.of("Primer párrafo en dos líneas.")), bloques.get(0));
        assertEquals(new BloqueContenido("subtitulo", List.of("Señales")), bloques.get(1));
        assertEquals(new BloqueContenido("lista", List.of("Uno", "Dos")), bloques.get(2));
        assertEquals(new BloqueContenido("consejo", List.of("Detente y verifica.")), bloques.get(3));
        assertEquals(new BloqueContenido("ejemplo",
                List.of("De: soporte@falso.com", "Asunto: Urgente")), bloques.get(4));
    }

    @Test
    @DisplayName("El HTML se conserva como texto (la vista lo escapa)")
    void noInterpretaHtml() {
        List<BloqueContenido> bloques = BloqueContenido.desde("<script>alert(1)</script>");
        assertEquals("<script>alert(1)</script>", bloques.get(0).lineas().get(0));
    }

    @Test
    @DisplayName("Contenido vacío no produce bloques")
    void vacio() {
        assertTrue(BloqueContenido.desde(null).isEmpty());
        assertTrue(BloqueContenido.desde("   \n\n ").isEmpty());
    }
}
