package com.sah.controller.api;

import com.sah.dto.EstudianteRequestDTO;
import com.sah.dto.ResultadoCargaDTO;
import com.sah.dto.UsuarioResponseDTO;
import com.sah.model.Usuario;
import com.sah.service.CargaUsuariosCsvService;
import com.sah.service.UsuarioService;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.List;

/**
 * API de estudiantes del administrador de empresa.
 *
 * GET  /api/estudiantes            -> estudiantes de SU empresa
 * POST /api/estudiantes            -> crea un estudiante en SU empresa (201)
 * POST /api/estudiantes/carga-csv  -> carga masiva de estudiantes de SU empresa
 *
 * Doble control:
 * 1. SecurityConfig: /api/estudiantes/** solo para ROLE_ADMIN_EMPRESA;
 *    cualquier otro rol (incluido ADMIN) recibe 403 antes de llegar aquí.
 * 2. UsuarioService#registrarEstudiante vuelve a comprobar el rol en la
 *    base de datos y toma la empresa del usuario autenticado.
 */
@RestController
@RequestMapping(value = "/api/estudiantes", produces = MediaType.APPLICATION_JSON_VALUE)
public class EstudianteController {

    private final UsuarioService usuarioService;
    private final CargaUsuariosCsvService cargaUsuariosCsvService;

    public EstudianteController(
            UsuarioService usuarioService,
            CargaUsuariosCsvService cargaUsuariosCsvService) {
        this.usuarioService = usuarioService;
        this.cargaUsuariosCsvService = cargaUsuariosCsvService;
    }

    @GetMapping
    public List<UsuarioResponseDTO> listar(Authentication autenticacion) {
        return usuarioService.listarEstudiantesDeMiEmpresa(autenticacion.getName()).stream()
                .map(UsuarioResponseDTO::desde)
                .toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<UsuarioResponseDTO> crear(
            @Valid @RequestBody EstudianteRequestDTO datos,
            Authentication autenticacion) {

        Usuario creado = usuarioService.registrarEstudiante(
                datos.aEntidad(), datos.password(), autenticacion.getName());

        URI ubicacion = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/usuarios/{id}")
                .buildAndExpand(creado.getId())
                .toUri();

        return ResponseEntity.created(ubicacion).body(UsuarioResponseDTO.desde(creado));
    }

    /**
     * Carga masiva de estudiantes de SU empresa (multipart, campo "archivo").
     * Cabecera mínima: nombres;apellidos;correo. 200 con el resumen; las
     * filas inválidas vuelven en "errores" con su línea.
     */
    @PostMapping(value = "/carga-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultadoCargaDTO cargarCsv(
            @RequestParam("archivo") MultipartFile archivo,
            Authentication autenticacion) throws IOException {

        try (InputStream contenido = archivo.getInputStream()) {
            return cargaUsuariosCsvService.cargarEstudiantes(
                    archivo.getOriginalFilename(), contenido, autenticacion.getName());
        }
    }
}
