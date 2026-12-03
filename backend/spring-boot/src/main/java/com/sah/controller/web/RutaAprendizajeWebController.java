package com.sah.controller.web;

import com.sah.dto.ResultadoEvaluacionDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.service.RutaAprendizajeService;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Ruta de aprendizaje del estudiante (solo rol empleado, ver SecurityConfig).
 *
 * | Método | Ruta                                          | Qué hace                          |
 * |--------|-----------------------------------------------|-----------------------------------|
 * | GET    | /curso/{asignacion}                           | módulos, lecciones y progreso     |
 * | GET    | /curso/{asignacion}/leccion/{leccion}         | contenido de una lección          |
 * | POST   | /curso/{asignacion}/leccion/{leccion}/completar | marca la lección y pasa a la siguiente |
 * | GET    | /curso/{asignacion}/evaluacion                | cuestionario de la evaluación final |
 * | POST   | /curso/{asignacion}/evaluacion                | califica y guarda el intento      |
 * | GET    | /curso/{asignacion}/evaluacion/resultado      | nota del último envío             |
 *
 * Todas las reglas están en RutaAprendizajeService.
 */
@Controller
@RequestMapping("/curso/{asignacionId}")
public class RutaAprendizajeWebController {

    private final RutaAprendizajeService rutaService;

    public RutaAprendizajeWebController(RutaAprendizajeService rutaService) {
        this.rutaService = rutaService;
    }

    @GetMapping
    public String ruta(@PathVariable Integer asignacionId, Authentication autenticacion,
                       Model model, RedirectAttributes flash) {

        return mostrar(flash, null, () -> {
            model.addAttribute("ruta", rutaService.verRuta(asignacionId, autenticacion.getName()));
            return "ruta/curso";
        });
    }

    @GetMapping("/leccion/{leccionId}")
    public String leccion(@PathVariable Integer asignacionId, @PathVariable Integer leccionId,
                          Authentication autenticacion, Model model, RedirectAttributes flash) {

        return mostrar(flash, asignacionId, () -> {
            model.addAttribute("leccion",
                    rutaService.verLeccion(asignacionId, leccionId, autenticacion.getName()));
            return "ruta/leccion";
        });
    }

    @PostMapping("/leccion/{leccionId}/completar")
    public String completarLeccion(@PathVariable Integer asignacionId, @PathVariable Integer leccionId,
                                   Authentication autenticacion, RedirectAttributes flash) {

        return mostrar(flash, asignacionId, () -> {
            Integer siguiente = rutaService.completarLeccion(
                    asignacionId, leccionId, autenticacion.getName());

            if (siguiente != null) {
                return "redirect:/curso/" + asignacionId + "/leccion/" + siguiente;
            }
            flash.addFlashAttribute("mensaje", "¡Terminaste todas las lecciones!");
            return "redirect:/curso/" + asignacionId;
        });
    }

    @GetMapping("/evaluacion")
    public String evaluacion(@PathVariable Integer asignacionId, Authentication autenticacion,
                             Model model, RedirectAttributes flash) {

        return mostrar(flash, asignacionId, () -> {
            model.addAttribute("cuestionario",
                    rutaService.verCuestionario(asignacionId, autenticacion.getName()));
            return "ruta/evaluacion";
        });
    }

    /**
     * Las respuestas llegan como campos "p{idPregunta}" = id de la opción.
     * Tras calificar se redirige (patrón POST-redirect-GET) para que
     * recargar la página no envíe otro intento.
     */
    @PostMapping("/evaluacion")
    public String enviarEvaluacion(@PathVariable Integer asignacionId,
                                   @RequestParam Map<String, String> campos,
                                   Authentication autenticacion, RedirectAttributes flash) {

        return mostrar(flash, null, () -> {
            try {
                ResultadoEvaluacionDTO resultado = rutaService.calificar(
                        asignacionId, respuestas(campos), autenticacion.getName());
                flash.addFlashAttribute("resultado", resultado);
                return "redirect:/curso/" + asignacionId + "/evaluacion/resultado";
            } catch (RecursoNoEncontradoException ex) {
                throw ex;
            } catch (IllegalArgumentException ex) {
                flash.addFlashAttribute("error", ex.getMessage());
                return "redirect:/curso/" + asignacionId + "/evaluacion";
            }
        });
    }

    @GetMapping("/evaluacion/resultado")
    public String resultado(@PathVariable Integer asignacionId, Model model) {
        // El resultado llega como atributo flash; si se recarga, ya no está
        if (!model.containsAttribute("resultado")) {
            return "redirect:/curso/" + asignacionId;
        }
        return "ruta/resultado";
    }

    // ---------- Apoyo ----------

    /**
     * Ejecuta la acción y traduce los errores de negocio en mensajes:
     * una asignación ajena o inexistente vuelve a "Mis capacitaciones";
     * una regla de la ruta (lección bloqueada, evaluación no habilitada)
     * vuelve a la ruta del curso.
     */
    private String mostrar(RedirectAttributes flash, Integer asignacionId, Supplier<String> accion) {
        try {
            return accion.get();
        } catch (RecursoNoEncontradoException | AccesoDenegadoException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/mis-capacitaciones";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return asignacionId == null
                    ? "redirect:/mis-capacitaciones"
                    : "redirect:/curso/" + asignacionId;
        }
    }

    private static Map<Integer, Integer> respuestas(Map<String, String> campos) {
        Map<Integer, Integer> respuestas = new HashMap<>();
        campos.forEach((nombre, valor) -> {
            if (nombre.startsWith("p")) {
                try {
                    respuestas.put(Integer.valueOf(nombre.substring(1)), Integer.valueOf(valor));
                } catch (NumberFormatException ignorado) {
                    // Campo ajeno al cuestionario (por ejemplo _csrf): se ignora
                }
            }
        });
        return respuestas;
    }
}
