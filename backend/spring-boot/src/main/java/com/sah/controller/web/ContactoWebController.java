package com.sah.controller.web;

import com.sah.dto.SolicitudContactoDTO;
import com.sah.service.ContactoService;
import com.sah.service.ContactoService.Verificacion;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

/**
 * Formulario público de contacto para empresas interesadas en SAH.
 * No exige sesión de usuario (SecurityConfig) pero sí el token CSRF, que
 * Thymeleaf agrega a cada formulario con th:action.
 *
 * Flujo: /contacto (datos) -> /contacto/verificar (código enviado al correo
 * de la empresa) -> /contacto/enviado. La solicitud pendiente vive en la
 * sesión HTTP del visitante; reglas en ContactoService.
 *
 * La IP se toma de la conexión (getRemoteAddr) y no del encabezado
 * X-Forwarded-For, que cualquiera puede falsificar para evadir el límite.
 */
@Controller
@RequestMapping("/contacto")
public class ContactoWebController {

    static final String PENDIENTE = "contactoPendiente";
    /** Sección de planes de la página principal (de ahí sale el plan del formulario). */
    static final String PAGINA_PLANES = "/landing/index.html#planes";

    private static final String MSJ_LIMITE = "Enviamos varios códigos desde tu conexión en la última hora. "
            + "Intenta de nuevo más tarde.";
    private static final String MSJ_ERROR_CORREO = "No pudimos enviar el correo en este momento. "
            + "Intenta de nuevo en unos minutos.";

    private final ContactoService contactoService;

    public ContactoWebController(ContactoService contactoService) {
        this.contactoService = contactoService;
    }

    // ---------- Paso 1: datos de la empresa ----------

    @GetMapping
    public String formulario(
            @RequestParam(required = false) String plan,
            @RequestParam(required = false) String expirado,
            HttpSession sesion,
            Model model) {

        // "Corregir datos" desde la verificación: se vuelve con lo ya escrito
        // (y si llega otro plan desde las tarjetas, se cambia solo el plan)
        Verificacion pendiente = (Verificacion) sesion.getAttribute(PENDIENTE);
        SolicitudContactoDTO datos = pendiente != null
                ? pendiente.solicitud().conPlan(plan)
                : SolicitudContactoDTO.vacio(plan);

        // El plan se elige en las tarjetas de la página principal; sin plan no hay formulario
        if (datos.plan() == null) {
            return "redirect:" + PAGINA_PLANES;
        }

        // ?expirado: el token CSRF venció con la página abierta (SecurityConfig)
        Map<String, String> errores = expirado == null ? Map.of() : ErroresFormulario.general(
                "La página estuvo abierta mucho tiempo y por seguridad venció. "
                        + "Vuelve a llenar el formulario y envíalo.");
        return mostrar(model, datos, errores);
    }

    @PostMapping
    public String enviar(
            @Valid @ModelAttribute("solicitud") SolicitudContactoDTO solicitud,
            BindingResult validacion,
            HttpServletRequest peticion,
            HttpSession sesion,
            Model model) {

        if (validacion.hasErrors()) {
            return mostrar(model, solicitud, ErroresFormulario.de(validacion));
        }

        ContactoService.Inicio inicio = contactoService.solicitarCodigo(solicitud, peticion.getRemoteAddr());
        return switch (inicio.resultado()) {
            case CODIGO_ENVIADO -> {
                sesion.setAttribute(PENDIENTE, inicio.verificacion());
                yield "redirect:/contacto/verificar";
            }
            case ROBOT -> "redirect:/contacto/enviado";
            case LIMITE_SUPERADO -> mostrar(model, solicitud, ErroresFormulario.general(MSJ_LIMITE));
            default -> mostrar(model, solicitud, ErroresFormulario.general(MSJ_ERROR_CORREO));
        };
    }

    // ---------- Paso 2: código de verificación ----------

    @GetMapping("/verificar")
    public String verificar(HttpSession sesion, Model model) {
        Verificacion pendiente = (Verificacion) sesion.getAttribute(PENDIENTE);
        if (pendiente == null) {
            return "redirect:/contacto";
        }
        model.addAttribute("pendiente", pendiente);
        return "contacto-verificar";
    }

    @PostMapping("/verificar")
    public String confirmar(
            @RequestParam(defaultValue = "") String codigo,
            HttpSession sesion,
            Model model) {

        Verificacion pendiente = (Verificacion) sesion.getAttribute(PENDIENTE);
        if (pendiente == null) {
            return "redirect:/contacto";
        }

        return switch (contactoService.confirmar(pendiente, codigo)) {
            case ENVIADA -> {
                sesion.removeAttribute(PENDIENTE);
                yield "redirect:/contacto/enviado";
            }
            case CODIGO_INCORRECTO -> mostrarVerificacion(model, pendiente,
                    "El código no es correcto. Te quedan " + pendiente.intentosRestantes() + " intentos.");
            case CODIGO_VENCIDO -> mostrarVerificacion(model, pendiente,
                    "El código venció. Pide uno nuevo con «Reenviar código».");
            case SIN_INTENTOS -> mostrarVerificacion(model, pendiente,
                    "Superaste los intentos permitidos para este código. Pide uno nuevo con «Reenviar código».");
            default -> mostrarVerificacion(model, pendiente, MSJ_ERROR_CORREO);
        };
    }

    @PostMapping("/reenviar")
    public String reenviar(
            HttpServletRequest peticion,
            HttpSession sesion,
            Model model,
            RedirectAttributes flash) {

        Verificacion pendiente = (Verificacion) sesion.getAttribute(PENDIENTE);
        if (pendiente == null) {
            return "redirect:/contacto";
        }

        return switch (contactoService.reenviarCodigo(pendiente, peticion.getRemoteAddr())) {
            case CODIGO_ENVIADO -> {
                flash.addFlashAttribute("aviso", "Te enviamos un código nuevo. El anterior ya no sirve.");
                yield "redirect:/contacto/verificar";
            }
            case LIMITE_SUPERADO -> mostrarVerificacion(model, pendiente, MSJ_LIMITE);
            default -> mostrarVerificacion(model, pendiente, MSJ_ERROR_CORREO);
        };
    }

    /** Página de confirmación (patrón PRG: recargar no reenvía el formulario). */
    @GetMapping("/enviado")
    public String enviado() {
        return "contacto-enviado";
    }

    private String mostrar(Model model, SolicitudContactoDTO solicitud, Map<String, String> errores) {
        model.addAttribute("solicitud", solicitud);
        model.addAttribute("errores", errores);
        return "contacto";
    }

    private String mostrarVerificacion(Model model, Verificacion pendiente, String error) {
        model.addAttribute("pendiente", pendiente);
        model.addAttribute("error", error);
        return "contacto-verificar";
    }
}
