package com.sah.controller.web;

import com.sah.dto.ResultadoAsignacionMultipleDTO;
import com.sah.model.Asignacion;
import com.sah.service.AsignacionService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

/**
 * Página de asignaciones (equivale a asignaciones.php, que en PHP
 * nunca se implementó). La usan el administrador (todas) y el
 * administrador de empresa (solo sus estudiantes): AsignacionService
 * decide qué ve y qué puede asignar cada rol.
 */
@Controller
@RequestMapping("/asignaciones")
public class AsignacionWebController {

    private final AsignacionService asignacionService;

    public AsignacionWebController(AsignacionService asignacionService) {
        this.asignacionService = asignacionService;
    }

    @GetMapping
    public String listar(
            @RequestParam(required = false) Asignacion.Estado estado,
            @RequestParam(required = false) Asignacion.Tipo tipo,
            Model model) {

        return pagina(model, estado, tipo, Map.of());
    }

    /**
     * Asigna uno o varios cursos al estudiante. Cada curso incluye su propia
     * evaluación final (ruta de aprendizaje): no se elige una evaluación aparte.
     */
    @PostMapping("/guardar")
    public String guardar(
            @RequestParam(required = false) Integer usuarioId,
            @RequestParam(name = "cursoIds", required = false) List<Integer> cursoIds,
            Model model,
            RedirectAttributes flash) {

        ResultadoAsignacionMultipleDTO resultado;
        try {
            resultado = asignacionService.asignarCursos(usuarioId, cursoIds);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return pagina(model, null, null, ErroresFormulario.general(ex.getMessage()));
        }

        if (!resultado.asignados().isEmpty()) {
            flash.addFlashAttribute("mensaje",
                    resultado.asignados().size() + " curso(s) asignado(s): "
                            + String.join(", ", resultado.asignados())
                            + ". El estudiante recibirá un aviso por correo.");
        }
        if (!resultado.omitidos().isEmpty()) {
            flash.addFlashAttribute("error",
                    "El estudiante ya tenía: " + String.join(", ", resultado.omitidos())
                            + ". No se asignaron de nuevo.");
        }
        return "redirect:/asignaciones";
    }

    private String pagina(
            Model model,
            Asignacion.Estado estado,
            Asignacion.Tipo tipo,
            Map<String, String> errores) {

        model.addAttribute("asignaciones", asignacionService.listarAsignaciones(estado, tipo));
        model.addAttribute("estudiantes", asignacionService.estudiantesAsignables());
        model.addAttribute("cursos", asignacionService.cursosAsignablesConEvaluacion());
        model.addAttribute("estado", estado);
        model.addAttribute("tipo", tipo);
        model.addAttribute("errores", errores);
        return "asignaciones/lista";
    }
}
