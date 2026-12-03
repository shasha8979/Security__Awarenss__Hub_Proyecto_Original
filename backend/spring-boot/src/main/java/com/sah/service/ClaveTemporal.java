package com.sah.service;

import java.security.SecureRandom;

/**
 * Contraseñas temporales para las cuentas nuevas (formulario, API y
 * carga CSV). La persona la recibe por correo y debe cambiarla al
 * ingresar por primera vez (Usuario#debeCambiarClave).
 */
public final class ClaveTemporal {

    // Sin caracteres que se confunden al leer (0/O, 1/l/I)
    private static final String ALFABETO =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    public static final int LONGITUD = 12;

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private ClaveTemporal() {
    }

    public static String generar() {
        StringBuilder clave = new StringBuilder(LONGITUD);
        for (int i = 0; i < LONGITUD; i++) {
            clave.append(ALFABETO.charAt(ALEATORIO.nextInt(ALFABETO.length())));
        }
        return clave.toString();
    }
}
