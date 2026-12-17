package com.sah.controller.web;

import com.sah.dto.UsuarioSesionDTO;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.service.ConsolaEmpresaService;
import com.sah.service.DetalleEstudianteService;
import com.sah.service.PlanService;
import com.sah.service.ReporteService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Avance de los estudiantes de la empresa del administrador de empresa. */
@Controller
public class SeguimientoWebController {

    private final ReporteService reporteService;
    private final ConsolaEmpresaService consolaEmpresaService;
    private final PlanService planService;
    private final DetalleEstudianteService detalleEstudianteService;

    public SeguimientoWebController(
            ReporteService reporteService,
            ConsolaEmpresaService consolaEmpresaService,
            PlanService planService,
            DetalleEstudianteService detalleEstudianteService) {
        this.reporteService = reporteService;
        this.consolaEmpresaService = consolaEmpresaService;
        this.planService = planService;
        this.detalleEstudianteService = detalleEstudianteService;
    }

    /**
     * Progreso detallado de un estudiante: lecciones vistas por curso y
     * notas de cada evaluación. Solo estudiantes de la empresa de la sesión.
     */
    @GetMapping("/seguimiento/estudiantes/{id}")
    public String detalleEstudiante(
            @PathVariable Integer id,
            @ModelAttribute("sesion") UsuarioSesionDTO sesion,
            Model model,
            RedirectAttributes flash) {
        try {
            model.addAttribute("detalle", detalleEstudianteService.detalle(id, sesion.empresaId()));
            return "seguimiento-estudiante";
        } catch (RecursoNoEncontradoException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/seguimiento";
        }
    }

    /**
     * Consola de seguimiento (estilo SIEM): indicadores, gráficas y
     * registro de eventos. La empresa sale de la sesión, no de la URL.
     */
    @GetMapping("/consola")
    public String consola(@ModelAttribute("sesion") UsuarioSesionDTO sesion, Model model) {
        model.addAttribute("consola", consolaEmpresaService.generar(sesion.empresaId(), sesion.empresa()));
        // Sin plan vigente, la consola lo avisa y enlaza a Mi plan (/planes)
        model.addAttribute("planVigente", planService.planVigente(sesion.empresaId()).orElse(null));
        return "consola";
    }

    @GetMapping("/seguimiento")
    public String seguimiento(@ModelAttribute("sesion") UsuarioSesionDTO sesion, Model model) {

        model.addAttribute("estudiantes", sesion.empresaId() == null
                ? List.of()
                : reporteService.generarAvancePorEstudiante(sesion.empresaId()));
        return "seguimiento";
    }
}
