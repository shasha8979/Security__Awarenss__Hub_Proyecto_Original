package com.sah.dto;

import com.sah.model.Usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos para que un administrador de empresa cree un estudiante.
 *
 * A propósito NO tiene rol, estado ni empresaId: el rol siempre es
 * "empleado" y la empresa es la del administrador que inició sesión
 * (UsuarioService#registrarEstudiante). Si el cliente envía esos campos
 * en el JSON o en el formulario, se ignoran.
 */
public record EstudianteRequestDTO(

        @NotBlank(message = "Los nombres son obligatorios")
        @Size(max = 100, message = "Los nombres no pueden superar 100 caracteres")
        String nombres,

        @NotBlank(message = "Los apellidos son obligatorios")
        @Size(max = 100, message = "Los apellidos no pueden superar 100 caracteres")
        String apellidos,

        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 150, message = "El correo no puede superar 150 caracteres")
        String correo,

        // Opcional: si no se envía, se genera una temporal que llega por
        // correo y el estudiante crea la suya al primer ingreso
        @Size(min = 8, max = 72,
                message = "La contraseña debe tener entre 8 y 72 caracteres")
        String password
) {

    /** Entidad sin contraseña ni empresa (las asigna el servicio). */
    public Usuario aEntidad() {
        Usuario usuario = new Usuario();
        usuario.setNombres(nombres);
        usuario.setApellidos(apellidos);
        usuario.setCorreo(correo);
        return usuario;
    }
}
