package com.sah.exception;

import java.util.Map;

/**
 * La tarjeta del pago simulado no pasó la validación. Lleva los errores
 * por campo (titular, numero, vencimiento, cvv) para mostrarlos junto a
 * cada campo del formulario.
 */
public class PagoInvalidoException extends IllegalArgumentException {

    private final transient Map<String, String> errores;

    public PagoInvalidoException(Map<String, String> errores) {
        super("Revisa los datos de la tarjeta.");
        this.errores = Map.copyOf(errores);
    }

    public Map<String, String> getErrores() {
        return errores;
    }
}
