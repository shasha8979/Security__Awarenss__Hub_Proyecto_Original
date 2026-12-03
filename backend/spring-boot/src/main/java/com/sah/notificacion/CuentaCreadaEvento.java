package com.sah.notificacion;

/**
 * Se publica cuando alguien crea una cuenta desde el formulario o la API
 * (el administrador crea un administrador de empresa, o el administrador
 * de empresa crea un estudiante).
 *
 * A diferencia de UsuarioRegistradoEvento (carga CSV), NO lleva la
 * contraseña: la eligió quien creó la cuenta y la entrega en persona.
 *
 * @param rol     texto para el correo: "Estudiante", "Administrador de empresa"...
 * @param empresa nombre de la empresa, o null si la cuenta no tiene
 */
public record CuentaCreadaEvento(
        String correo,
        String nombres,
        String rol,
        String empresa
) {

    /** Nombre del rol como se muestra en la plataforma. */
    public static String nombreRol(String rolInterno) {
        if ("admin".equals(rolInterno)) {
            return "Administrador general";
        }
        if ("admin_empresa".equals(rolInterno)) {
            return "Administrador de empresa";
        }
        if ("empleado".equals(rolInterno)) {
            return "Estudiante";
        }
        return rolInterno;
    }
}
