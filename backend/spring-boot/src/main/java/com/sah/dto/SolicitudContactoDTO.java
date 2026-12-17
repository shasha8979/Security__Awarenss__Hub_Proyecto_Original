package com.sah.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.io.Serializable;
import java.util.List;

/**
 * Solicitud que envía una empresa desde el formulario público de contacto
 * (/contacto). No se guarda en la base de datos: llega por correo al
 * equipo de SAH, que la gestiona y responde a la empresa.
 *
 * - sitioWeb: campo trampa (honeypot) oculto con CSS. Una persona no lo
 *   ve ni lo llena; un robot que completa todos los campos sí. Si llega
 *   con texto, la solicitud se descarta en silencio.
 */
public record SolicitudContactoDTO(

        @NotBlank(message = "El nombre de la empresa es obligatorio")
        @Size(max = 150, message = "El nombre de la empresa no puede superar 150 caracteres")
        String empresa,

        @Size(max = 20, message = "El NIT no puede superar 20 caracteres")
        @Pattern(regexp = "^$|[0-9][0-9.\\-]*", message = "El NIT solo puede tener números, puntos y guion")
        String nit,

        @NotBlank(message = "El nombre de contacto es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
        String nombreContacto,

        @Size(max = 100, message = "El cargo no puede superar 100 caracteres")
        String cargo,

        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 150, message = "El correo no puede superar 150 caracteres")
        String correo,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "\\+?[0-9 ()\\-]{7,20}", message = "Escribe un teléfono válido (7 a 20 dígitos)")
        String telefono,

        @NotBlank(message = "Elige un plan en la página de planes")
        @Pattern(regexp = "Básico|Profesional|Empresarial", message = "Elige un plan en la página de planes")
        String plan,

        @Size(max = 1500, message = "El mensaje no puede superar 1500 caracteres")
        String mensaje,

        @NotNull(message = "Debes autorizar el tratamiento de tus datos para que podamos contactarte")
        @AssertTrue(message = "Debes autorizar el tratamiento de tus datos para que podamos contactarte")
        Boolean aceptaDatos,

        String sitioWeb
) implements Serializable {

    public static final List<String> OPCIONES_PLAN = List.of("Básico", "Profesional", "Empresarial");

    /** Formulario vacío con el plan que la empresa eligió en la página de planes (null si no es válido). */
    public static SolicitudContactoDTO vacio(String plan) {
        String elegido = plan != null && OPCIONES_PLAN.contains(plan) ? plan : null;
        return new SolicitudContactoDTO(null, null, null, null, null, null, elegido, null, null, null);
    }

    /** Misma solicitud con otro plan (si el plan no es válido, se deja el que tenía). */
    public SolicitudContactoDTO conPlan(String otroPlan) {
        if (otroPlan == null || !OPCIONES_PLAN.contains(otroPlan)) {
            return this;
        }
        return new SolicitudContactoDTO(empresa, nit, nombreContacto, cargo, correo, telefono,
                otroPlan, mensaje, aceptaDatos, sitioWeb);
    }

    /** true si el campo trampa llegó con texto (probable robot). */
    public boolean esRobot() {
        return sitioWeb != null && !sitioWeb.isBlank();
    }
}
