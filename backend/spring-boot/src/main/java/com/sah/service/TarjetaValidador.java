package com.sah.service;

import com.sah.dto.PagoTarjetaDTO;
import com.sah.model.CompraPlan.MarcaTarjeta;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Validación de una tarjeta Visa o Mastercard para el pago simulado.
 *
 * Revisa lo mismo que una pasarela antes de cobrar: marca por los
 * primeros dígitos, longitud, dígito de control (algoritmo de Luhn),
 * vencimiento y CVV. No consulta al banco: el pago no es real.
 *
 * Nunca devuelve ni registra el número completo; solo la marca y los
 * últimos 4 dígitos.
 */
public final class TarjetaValidador {

    private TarjetaValidador() {
    }

    /** Lo único que se guarda de una tarjeta válida. */
    public record TarjetaAceptada(MarcaTarjeta marca, String ultimosDigitos) {
    }

    /**
     * Errores por campo (vacío si la tarjeta es válida) y, si es válida,
     * la marca y los últimos 4 dígitos.
     */
    public record Resultado(Map<String, String> errores, TarjetaAceptada tarjeta) {

        public boolean esValida() {
            return errores.isEmpty();
        }
    }

    /** Quita espacios y guiones ("4111 1111-1111 1111" -> "4111111111111111"). */
    static String limpiar(String numero) {
        return numero == null ? "" : numero.replaceAll("[\\s-]", "");
    }

    /**
     * Visa: empieza por 4 y tiene 13, 16 o 19 dígitos.
     * Mastercard: 16 dígitos que empiezan entre 51-55 o entre 2221-2720.
     */
    static Optional<MarcaTarjeta> marca(String digitos) {
        if (!digitos.matches("\\d+")) {
            return Optional.empty();
        }
        int largo = digitos.length();

        if (digitos.startsWith("4") && (largo == 13 || largo == 16 || largo == 19)) {
            return Optional.of(MarcaTarjeta.visa);
        }
        if (largo == 16) {
            int dos = Integer.parseInt(digitos.substring(0, 2));
            int cuatro = Integer.parseInt(digitos.substring(0, 4));
            if ((dos >= 51 && dos <= 55) || (cuatro >= 2221 && cuatro <= 2720)) {
                return Optional.of(MarcaTarjeta.mastercard);
            }
        }
        return Optional.empty();
    }

    /** Algoritmo de Luhn: detecta números mal escritos (un dígito cambiado o invertido). */
    static boolean pasaLuhn(String digitos) {
        int suma = 0;
        boolean duplicar = false;
        for (int i = digitos.length() - 1; i >= 0; i--) {
            int d = digitos.charAt(i) - '0';
            if (duplicar) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            suma += d;
            duplicar = !duplicar;
        }
        return suma % 10 == 0;
    }

    /** Valida la tarjeta con el mes actual como referencia de vencimiento. */
    public static Resultado validar(PagoTarjetaDTO pago, YearMonth mesActual) {
        Map<String, String> errores = new LinkedHashMap<>();

        if (pago.titular() == null || pago.titular().isBlank()) {
            errores.put("titular", "Escribe el nombre como aparece en la tarjeta.");
        } else if (!pago.titular().trim().matches("[\\p{L} .'-]{3,100}")) {
            errores.put("titular", "El nombre solo puede tener letras y espacios.");
        }

        String digitos = limpiar(pago.numero());
        Optional<MarcaTarjeta> marca = marca(digitos);
        if (digitos.isEmpty()) {
            errores.put("numero", "Escribe el número de la tarjeta.");
        } else if (marca.isEmpty()) {
            errores.put("numero", "Solo se aceptan tarjetas Visa o Mastercard.");
        } else if (!pasaLuhn(digitos)) {
            errores.put("numero", "El número de la tarjeta no es válido. Revisa que esté bien escrito.");
        }

        YearMonth vence = null;
        try {
            int mes = Integer.parseInt(pago.mesVencimiento());
            int anio = Integer.parseInt(pago.anioVencimiento());
            vence = YearMonth.of(anio, mes);
        } catch (RuntimeException ex) {
            errores.put("vencimiento", "Elige el mes y el año de vencimiento.");
        }
        if (vence != null && vence.isBefore(mesActual)) {
            errores.put("vencimiento", "La tarjeta está vencida.");
        }

        if (pago.cvv() == null || !pago.cvv().matches("\\d{3}")) {
            errores.put("cvv", "El CVV son los 3 dígitos del reverso de la tarjeta.");
        }

        if (!errores.isEmpty()) {
            return new Resultado(errores, null);
        }
        return new Resultado(errores, new TarjetaAceptada(
                marca.orElseThrow(), digitos.substring(digitos.length() - 4)));
    }
}
