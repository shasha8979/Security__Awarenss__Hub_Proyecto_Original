package com.sah.service;

import com.sah.dto.PagoTarjetaDTO;
import com.sah.model.CompraPlan.MarcaTarjeta;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validación de tarjetas del pago simulado. Los números son los de
 * prueba que publican las marcas (no son tarjetas reales).
 */
class TarjetaValidadorTest {

    private static final YearMonth HOY = YearMonth.of(2026, 12);

    private static PagoTarjetaDTO pago(String numero, String mes, String anio, String cvv) {
        return new PagoTarjetaDTO("Paula Rodríguez", numero, mes, anio, cvv);
    }

    @Test
    @DisplayName("Visa válida: solo se conservan la marca y los últimos 4 dígitos")
    void visaValida() {
        TarjetaValidador.Resultado r = TarjetaValidador.validar(
                pago("4111 1111 1111 1111", "12", "2028", "123"), HOY);

        assertTrue(r.esValida());
        assertEquals(MarcaTarjeta.visa, r.tarjeta().marca());
        assertEquals("1111", r.tarjeta().ultimosDigitos());
        assertFalse(r.tarjeta().toString().contains("4111111111111111"));
    }

    @Test
    @DisplayName("Mastercard válida, serie 51-55 y serie 2221-2720, con guiones")
    void mastercardValida() {
        TarjetaValidador.Resultado clasica = TarjetaValidador.validar(
                pago("5555-5555-5555-4444", "01", "2027", "321"), HOY);
        TarjetaValidador.Resultado serie2 = TarjetaValidador.validar(
                pago("2223003122003222", "06", "2030", "999"), HOY);

        assertEquals(MarcaTarjeta.mastercard, clasica.tarjeta().marca());
        assertEquals("4444", clasica.tarjeta().ultimosDigitos());
        assertEquals(MarcaTarjeta.mastercard, serie2.tarjeta().marca());
    }

    @Test
    @DisplayName("Otras marcas (American Express) se rechazan")
    void otraMarca() {
        TarjetaValidador.Resultado r = TarjetaValidador.validar(
                pago("378282246310005", "12", "2028", "123"), HOY);

        assertEquals("Solo se aceptan tarjetas Visa o Mastercard.", r.errores().get("numero"));
        assertNull(r.tarjeta());
    }

    @Test
    @DisplayName("Un dígito mal escrito falla el control de Luhn")
    void luhn() {
        assertTrue(TarjetaValidador.pasaLuhn("4111111111111111"));
        assertFalse(TarjetaValidador.pasaLuhn("4111111111111112"));

        TarjetaValidador.Resultado r = TarjetaValidador.validar(
                pago("4111111111111112", "12", "2028", "123"), HOY);
        assertTrue(r.errores().get("numero").startsWith("El número de la tarjeta no es válido"));
    }

    @Test
    @DisplayName("Tarjeta vencida, CVV incompleto y titular con números: un error por campo")
    void erroresPorCampo() {
        TarjetaValidador.Resultado r = TarjetaValidador.validar(
                new PagoTarjetaDTO("Paula 123", "4111111111111111", "11", "2026", "12"), HOY);

        assertEquals("La tarjeta está vencida.", r.errores().get("vencimiento"));
        assertTrue(r.errores().containsKey("cvv"));
        assertTrue(r.errores().containsKey("titular"));
        assertFalse(r.esValida());
    }

    @Test
    @DisplayName("Vence este mismo mes: todavía es válida")
    void venceEsteMes() {
        assertTrue(TarjetaValidador.validar(
                pago("4111111111111111", "12", "2026", "123"), HOY).esValida());
    }

    @Test
    @DisplayName("El DTO nunca muestra el número ni el CVV (por si llega a un log)")
    void dtoNoExponeDatos() {
        PagoTarjetaDTO dto = pago("4111111111111111", "12", "2028", "123");

        assertFalse(dto.toString().contains("4111111111111111"));
        assertFalse(dto.toString().contains("123"));
        assertEquals("", dto.sinDatosSensibles().numero());
        assertEquals("", dto.sinDatosSensibles().cvv());
    }
}
