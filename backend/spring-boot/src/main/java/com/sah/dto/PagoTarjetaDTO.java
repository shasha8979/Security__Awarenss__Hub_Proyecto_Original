package com.sah.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos de la tarjeta que llegan del formulario de pago.
 *
 * Solo viven en memoria durante la petición: PlanService los valida
 * (TarjetaValidador) y guarda únicamente la marca y los últimos 4
 * dígitos. numero y cvv nunca se guardan, no se muestran de vuelta en
 * el formulario y no aparecen en toString() (por si algo lo escribe
 * en un log).
 */
public record PagoTarjetaDTO(

        @NotBlank(message = "Escribe el nombre como aparece en la tarjeta")
        @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
        String titular,

        @NotBlank(message = "Escribe el número de la tarjeta")
        @Size(max = 30, message = "El número de la tarjeta no es válido")
        String numero,

        @NotBlank(message = "Elige el mes de vencimiento")
        String mesVencimiento,

        @NotBlank(message = "Elige el año de vencimiento")
        String anioVencimiento,

        @NotBlank(message = "Escribe el código de seguridad (CVV)")
        @Size(max = 4, message = "El CVV tiene 3 dígitos")
        String cvv
) {

    public static PagoTarjetaDTO vacio() {
        return new PagoTarjetaDTO("", "", "", "", "");
    }

    /** Para volver a mostrar el formulario tras un error, sin número ni CVV. */
    public PagoTarjetaDTO sinDatosSensibles() {
        return new PagoTarjetaDTO(titular, "", mesVencimiento, anioVencimiento, "");
    }

    @Override
    public String toString() {
        return "PagoTarjetaDTO[titular=" + titular + ", numero=****, cvv=***]";
    }
}
