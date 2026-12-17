package com.sah.controller.web;

import com.sah.dto.UsuarioSesionDTO;
import com.sah.service.PlanService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * "Mi plan" del administrador de empresa: GET /planes.
 *
 * Solo consulta. La empresa elige el plan en el formulario público de
 * contacto y el equipo de SAH se lo asigna desde Empresas
 * (EmpresaWebController). Solo ADMIN_EMPRESA (SecurityConfig).
 */
@Controller
@RequestMapping("/planes")
public class PlanWebController {

    private final PlanService planService;
    private final String correoSah;

    public PlanWebController(PlanService planService,
                             @Value("${sah.correo.contacto:}") String correoSah) {
        this.planService = planService;
        this.correoSah = correoSah;
    }

    @GetMapping
    public String miPlan(@ModelAttribute("sesion") UsuarioSesionDTO sesion, Model model) {
        model.addAttribute("planVigente", planService.planVigente(sesion.empresaId()).orElse(null));
        model.addAttribute("ultimoPlan", planService.ultimoPlan(sesion.empresaId()).orElse(null));
        model.addAttribute("estudiantesActivos", planService.estudiantesActivos(sesion.empresaId()));
        // Correo del equipo para pedir cambios (vacío si no está configurado)
        model.addAttribute("correoSah", correoSah);
        return "planes/lista";
    }
}
