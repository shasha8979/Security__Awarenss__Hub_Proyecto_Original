package com.sah.controller.web;

import com.sah.dto.PagoTarjetaDTO;
import com.sah.dto.UsuarioSesionDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.PagoInvalidoException;
import com.sah.model.CompraPlan;
import com.sah.model.Plan;
import com.sah.service.PlanService;

import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Planes de capacitación para el administrador de empresa:
 *   GET  /planes             -> elegir un plan
 *   GET  /planes/{id}/pago   -> formulario de la tarjeta (Visa o Mastercard)
 *   POST /planes/{id}/pago   -> pago simulado; avisa por correo al equipo de SAH
 *
 * Solo ADMIN_EMPRESA (SecurityConfig). Las reglas están en PlanService.
 * El número de la tarjeta y el CVV nunca se devuelven al formulario.
 */
@Controller
@RequestMapping("/planes")
public class PlanWebController {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PlanService planService;

    public PlanWebController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public String listar(@ModelAttribute("sesion") UsuarioSesionDTO sesion, Model model) {
        model.addAttribute("planes", planService.listarPlanesActivos());
        model.addAttribute("planVigente", planService.planVigente(sesion.empresaId()).orElse(null));
        model.addAttribute("estudiantesActivos", planService.estudiantesActivos(sesion.empresaId()));
        return "planes/lista";
    }

    @GetMapping("/{id}/pago")
    public String pago(@PathVariable Integer id, Model model, RedirectAttributes flash) {
        try {
            return formulario(model, planService.buscarPlanActivo(id), PagoTarjetaDTO.vacio(), Map.of());
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/planes";
        }
    }

    @PostMapping("/{id}/pago")
    public String pagar(
            @PathVariable Integer id,
            @Valid @ModelAttribute("pago") PagoTarjetaDTO pago,
            BindingResult validacion,
            Authentication autenticacion,
            Model model,
            RedirectAttributes flash) {

        Plan plan;
        try {
            plan = planService.buscarPlanActivo(id);
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/planes";
        }

        if (validacion.hasErrors()) {
            return formulario(model, plan, pago.sinDatosSensibles(), ErroresFormulario.de(validacion));
        }

        try {
            CompraPlan compra = planService.comprar(autenticacion.getName(), id, pago);
            flash.addFlashAttribute("mensaje", "¡Listo! Tu empresa adquirió el plan "
                    + plan.getNombre() + " con la tarjeta "
                    + compra.getMarcaTarjeta().etiqueta() + " terminada en "
                    + compra.getUltimosDigitos() + ". Vigente hasta "
                    + compra.getVigenteHasta().format(FECHA) + ".");
            return "redirect:/planes";

        } catch (PagoInvalidoException ex) {
            return formulario(model, plan, pago.sinDatosSensibles(), ex.getErrores());
        } catch (AccesoDenegadoException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
            return "redirect:/planes";
        } catch (IllegalArgumentException ex) {
            return formulario(model, plan, pago.sinDatosSensibles(),
                    ErroresFormulario.general(ex.getMessage()));
        }
    }

    private String formulario(Model model, Plan plan, PagoTarjetaDTO pago, Map<String, String> errores) {
        int anioActual = Year.now().getValue();
        model.addAttribute("plan", plan);
        model.addAttribute("pago", pago);
        model.addAttribute("errores", errores);
        model.addAttribute("meses", IntStream.rangeClosed(1, 12)
                .mapToObj(m -> String.format("%02d", m)).toList());
        model.addAttribute("anios", IntStream.rangeClosed(anioActual, anioActual + 10)
                .mapToObj(String::valueOf).toList());
        return "planes/pago";
    }
}
