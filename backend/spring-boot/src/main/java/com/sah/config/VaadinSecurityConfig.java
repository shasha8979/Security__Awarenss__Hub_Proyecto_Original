package com.sah.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

/**
 * Seguridad de las pantallas Vaadin del módulo de evaluaciones,
 * resultados y reportes (integrante 3).
 *
 * Es una cadena aparte que solo atiende /vaadin/** y /VAADIN/**, así no
 * cambia las reglas de SecurityConfig (API REST y páginas Thymeleaf):
 *
 * - No hay un segundo login: se usa la misma sesión del formulario
 *   /login. Sin sesión, el navegador va a /login.
 * - Todas las pantallas Vaadin son de administración: solo ROLE_ADMIN.
 *   La regla se aplica en el servidor a cada petición de Vaadin (carga
 *   de la página y eventos), así que no depende del menú.
 * - /VAADIN/** son los archivos JavaScript y CSS propios de Vaadin, sin
 *   datos: públicos, como /admin/css/** en las páginas Thymeleaf.
 * - CSRF de Spring desactivado solo aquí: Vaadin envía su propio token
 *   anti-CSRF en cada petición y lo valida en el servidor.
 */
@Configuration
public class VaadinSecurityConfig {

    @Bean
    @Order(0)
    public SecurityFilterChain vaadinSecurityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider authenticationProvider)
            throws Exception {

        http
                .securityMatcher("/vaadin/**", "/VAADIN/**")
                .authenticationProvider(authenticationProvider)
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers("/VAADIN/**").permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")))
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable());

        return http.build();
    }
}
