package com.sah.controller.web;

import com.sah.dto.UsuarioSesionDTO;
import com.sah.service.ConsolaEmpresaService;
import com.sah.service.ReporteService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/** Avance de los estudiantes de la empresa del administrador de empresa. */
@Controller
public class SeguimientoWebController {

    private final ReporteService reporteService;
    private final ConsolaEmpresaService consolaEmpresaService;

    public SeguimientoWebController(
            ReporteService reporteService,
            ConsolaEmpresaService consolaEmpresaService) {
        this.reporteService = reporteService;
        this.consolaEmpresaService = consolaEmpresaService;
    }

    /**
     * Consola de seguimiento (estilo SIEM): indicadores, gráficas y
     * registro de eventos. La empresa sale de la sesión, no de la URL.
     */
    @GetMapping("/consola")
    public String consola(@ModelAttribute("sesion") UsuarioSesionDTO sesion, Model model) {
        model.addAttribute("consola", consolaEmpresaService.generar(sesion.empresaId(), sesion.empresa()));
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
