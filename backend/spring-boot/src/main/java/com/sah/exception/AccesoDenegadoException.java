package com.sah.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * El usuario autenticado no puede realizar la operación (403).
 * Se usa cuando la regla depende de los datos (por ejemplo, el rol
 * del usuario frente a la asignación) y no solo de la ruta.
 *
 * - API REST: ManejadorGlobalErrores responde 403 en JSON.
 * - Páginas web: @ResponseStatus hace que Spring responda 403 y muestre
 *   templates/error.html, si el controlador no la captura antes.
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class AccesoDenegadoException extends RuntimeException {

    public AccesoDenegadoException(String mensaje) {
        super(mensaje);
    }
}
