package com.sah.config;

import com.sah.model.Usuario;
import com.sah.repository.UsuarioRepository;
import com.sah.service.UsuarioDetailsService;
import com.sah.views.LoginView;
import com.vaadin.flow.spring.security.VaadinSecurityConfigurer;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider(
            UsuarioDetailsService usuarioDetailsService,
            PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider provider =
                new DaoAuthenticationProvider(usuarioDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return provider;
    }

    /**
     * Seguridad de la API REST (/api/**), separada de la interfaz Vaadin.
     *
     * - HTTP Basic: el cliente (Postman, Thunder Client) envia usuario y
     *   contrasena en cada peticion; debe usarse sobre HTTPS en produccion.
     * - Sin sesion (STATELESS): no se crean cookies de sesion.
     * - CSRF desactivado: CSRF ataca sesiones basadas en cookies, y esta
     *   API no las usa. La interfaz Vaadin mantiene su proteccion CSRF.
     * - 401 si no hay credenciales validas, 403 si el rol no alcanza;
     *   ambos en JSON.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider authenticationProvider,
            UsuarioRepository usuarioRepository)
            throws Exception {

        http
                .securityMatcher("/api/**")
                .authenticationProvider(authenticationProvider)
                .authorizeHttpRequests(reglas -> reglas
                        // Consultar el catalogo de capacitacion: cualquier
                        // usuario autenticado (admin, admin_empresa, estudiante)
                        .requestMatchers(HttpMethod.GET,
                                "/api/cursos/**", "/api/evaluaciones/**").authenticated()
                        // Asignaciones: cada rol ve las suyas y el estudiante
                        // registra su avance; AsignacionService filtra por rol
                        .requestMatchers(HttpMethod.GET, "/api/asignaciones").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/asignaciones/*/avance")
                                .hasRole("EMPLEADO")
                        // Calificar evaluaciones completadas: el admin o el
                        // admin de empresa (AsignacionService limita la empresa)
                        .requestMatchers(HttpMethod.PATCH, "/api/asignaciones/*/calificacion")
                                .hasAnyRole("ADMIN", "ADMIN_EMPRESA")
                        // Crear y consultar estudiantes: SOLO el administrador
                        // de empresa (el ADMIN del sistema también recibe 403)
                        .requestMatchers("/api/estudiantes/**").hasRole("ADMIN_EMPRESA")
                        // Crear, editar o desactivar cursos y evaluaciones, y
                        // todo lo de empresas y usuarios: solo administrador
                        .anyRequest().hasRole("ADMIN")
                )
                .httpBasic(basic -> basic.authenticationEntryPoint(
                        (peticion, respuesta, ex) -> escribirError(
                                peticion, respuesta, 401, "Unauthorized",
                                "Debes autenticarte con un usuario válido.")
                ))
                .exceptionHandling(errores -> errores.accessDeniedHandler(
                        (peticion, respuesta, ex) -> escribirError(
                                peticion, respuesta, 403, "Forbidden",
                                "Tu rol no tiene permiso para esta operación.")
                ))
                .sessionManagement(sesion ->
                        sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                // Con la contraseña temporal del correo no se usa la API:
                // primero hay que crear la personal en la plataforma web
                .addFilterAfter(filtroClaveTemporal(usuarioRepository),
                        BasicAuthenticationFilter.class);

        return http.build();
    }

    private static OncePerRequestFilter filtroClaveTemporal(UsuarioRepository usuarioRepository) {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest peticion,
                                            HttpServletResponse respuesta,
                                            FilterChain cadena)
                    throws ServletException, IOException {

                Authentication autenticacion =
                        SecurityContextHolder.getContext().getAuthentication();

                boolean debeCambiar = autenticacion != null
                        && autenticacion.isAuthenticated()
                        && usuarioRepository.findByCorreo(autenticacion.getName())
                                .map(Usuario::isDebeCambiarClave)
                                .orElse(false);

                if (debeCambiar) {
                    escribirError(peticion, respuesta, 403, "Forbidden",
                            "Debes crear tu contraseña personal: ingresa a la plataforma "
                                    + "web con la contraseña temporal que te llegó por correo.");
                    return;
                }

                cadena.doFilter(peticion, respuesta);
            }
        };
    }

    /**
     * Seguridad de la interfaz Vaadin (vistas Java en com.sah.views):
     * login con formulario, sesión por cookie y protección CSRF de Vaadin.
     *
     * Qué rol entra a cada pantalla lo deciden las anotaciones de cada
     * vista (@RolesAllowed), que Vaadin revisa en el servidor en cada
     * navegación, aunque se escriba la URL a mano.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain vaadinSecurityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider authenticationProvider)
            throws Exception {

        http.authenticationProvider(authenticationProvider);

        http.authorizeHttpRequests(reglas -> reglas
                // El contenido del curso exige sesión
                .requestMatchers("/landing/Interface_User/**").authenticated()
                // Página pública (HTML + CSS de frontend/) y hoja de estilos
                // del tema, que también necesita la página de login
                .requestMatchers("/landing/**", "/styles/**").permitAll()
                // /error: Spring reenvía aquí los 404, 405 y 415 de la API.
                // Si exigiera sesión, esos códigos llegarían como 403.
                .requestMatchers("/error").permitAll());

        http.with(VaadinSecurityConfigurer.vaadin(), configurer ->
                configurer.loginView(LoginView.class));

        return http.build();
    }

    private static void escribirError(
            HttpServletRequest peticion,
            HttpServletResponse respuesta,
            int estado,
            String error,
            String mensaje) throws IOException {

        respuesta.setStatus(estado);
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");

        // Mismo formato que ErrorRespuestaDTO
        respuesta.getWriter().write(
                "{\"fecha\":\"" + LocalDateTime.now() + "\","
                        + "\"estado\":" + estado + ","
                        + "\"error\":\"" + error + "\","
                        + "\"mensaje\":\"" + mensaje + "\","
                        + "\"ruta\":\"" + json(peticion.getRequestURI()) + "\","
                        + "\"campos\":{}}"
        );
    }

    private static String json(String texto) {
        return texto == null ? "" : texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
