
package com.sah.service;

import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.DatoDuplicadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            EmpresaRepository empresaRepository,
            PasswordEncoder passwordEncoder,
            EntityManager entityManager) {

        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<Usuario> listarUsuarios() {
        return usuarioRepository.findAll();
    }

    /**
     * Búsqueda de la página de usuarios: texto en nombres, apellidos o
     * correo y estado ("activo", "inactivo"; vacío o "todos" = sin filtro).
     */
    @Transactional(readOnly = true)
    public List<Usuario> buscarUsuarios(String texto, String estado) {
        String buscado = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);

        return listarUsuarios().stream()
                .filter(u -> estado == null || estado.isBlank() || "todos".equals(estado)
                        || estado.equals(u.getEstado()))
                .filter(u -> buscado.isEmpty()
                        || (u.getNombres() + " " + u.getApellidos() + " " + u.getCorreo())
                                .toLowerCase(Locale.ROOT).contains(buscado))
                .sorted(java.util.Comparator.comparing(Usuario::getId))
                .toList();
    }

    // ============================================================
    // OPERACIONES SEGÚN QUIÉN LAS PIDE (páginas web de usuarios)
    // ============================================================
    // El administrador del sistema gestiona a todos. El administrador
    // de empresa solo gestiona ESTUDIANTES de SU empresa: la empresa y
    // el rol se fijan aquí, en el servidor, sin importar lo que llegue
    // del formulario.

    /** Lista de la página de usuarios: todos (admin) o los estudiantes de su empresa. */
    @Transactional(readOnly = true)
    public List<Usuario> buscarUsuariosComo(String correoSolicitante, String texto, String estado) {
        Usuario solicitante = buscarPorCorreo(correoSolicitante);
        List<Usuario> encontrados = buscarUsuarios(texto, estado);

        if (!esAdminEmpresa(solicitante)) {
            return encontrados;
        }
        Integer empresaId = empresaDe(solicitante).getId();
        return encontrados.stream()
                .filter(u -> "empleado".equals(u.getRol()))
                .filter(u -> u.getEmpresa() != null && empresaId.equals(u.getEmpresa().getId()))
                .toList();
    }

    /** Usuario a editar, si el solicitante puede gestionarlo. */
    @Transactional(readOnly = true)
    public Usuario buscarPorIdComo(Integer id, String correoSolicitante) {
        Usuario usuario = buscarPorId(id);
        verificarPuedeGestionar(buscarPorCorreo(correoSolicitante), usuario);
        return usuario;
    }

    /** Empresas que puede elegir el solicitante en el formulario. */
    @Transactional(readOnly = true)
    public List<Empresa> listarEmpresasParaFormulario(String correoSolicitante) {
        Usuario solicitante = buscarPorCorreo(correoSolicitante);
        if (esAdminEmpresa(solicitante)) {
            return List.of(empresaDe(solicitante));
        }
        return listarEmpresasActivas();
    }

    public Usuario registrarUsuarioComo(
            Usuario usuario, String password, Integer empresaId, String correoSolicitante) {

        Usuario solicitante = buscarPorCorreo(correoSolicitante);
        if (esAdminEmpresa(solicitante)) {
            usuario.setRol("empleado");
            empresaId = empresaDe(solicitante).getId();
        }
        return registrarUsuario(usuario, password, empresaId);
    }

    public Usuario actualizarUsuarioComo(
            Integer id, Usuario datos, String nuevaPassword, Integer empresaId,
            String correoSolicitante) {

        Usuario solicitante = buscarPorCorreo(correoSolicitante);
        verificarPuedeGestionar(solicitante, buscarPorId(id));
        if (esAdminEmpresa(solicitante)) {
            datos.setRol("empleado");
            empresaId = empresaDe(solicitante).getId();
        }
        return actualizarUsuario(id, datos, nuevaPassword, empresaId);
    }

    public Usuario establecerEstadoComo(Integer id, String estado, String correoSolicitante) {
        verificarPuedeGestionar(buscarPorCorreo(correoSolicitante), buscarPorId(id));
        return establecerEstado(id, estado, correoSolicitante);
    }

    private void verificarPuedeGestionar(Usuario solicitante, Usuario usuario) {
        if (!esAdminEmpresa(solicitante)) {
            return;
        }
        Integer empresaId = empresaDe(solicitante).getId();
        boolean esSuEstudiante = "empleado".equals(usuario.getRol())
                && usuario.getEmpresa() != null
                && empresaId.equals(usuario.getEmpresa().getId());
        if (!esSuEstudiante) {
            throw new AccesoDenegadoException(
                    "Solo puedes gestionar estudiantes de tu empresa.");
        }
    }

    private static boolean esAdminEmpresa(Usuario usuario) {
        return "admin_empresa".equals(usuario.getRol());
    }

    private static Empresa empresaDe(Usuario adminEmpresa) {
        if (adminEmpresa.getEmpresa() == null) {
            throw new AccesoDenegadoException("Tu cuenta no tiene una empresa asignada.");
        }
        return adminEmpresa.getEmpresa();
    }

    /** Usuario que inició sesión (con su empresa), para las páginas web. */
    @Transactional(readOnly = true)
    public Usuario buscarPorCorreo(String correo) {
        return usuarioRepository.findByCorreo(correo)
                .flatMap(u -> usuarioRepository.findById(u.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No existe un usuario con el correo " + correo + "."));
    }

    /** true si hay al menos un administrador del sistema que puede iniciar sesión. */
    @Transactional(readOnly = true)
    public boolean existeAdministradorActivo() {
        return usuarioRepository.existsByRolAndEstado("admin", "activo");
    }

    @Transactional(readOnly = true)
    public Usuario buscarPorId(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "No existe un usuario con id " + id + "."
                        )
                );
    }

    /**
     * Activa o desactiva un usuario. Un usuario inactivo no puede
     * iniciar sesion (lo verifica UsuarioDetailsService).
     *
     * @param correoSolicitante correo del usuario autenticado que hace
     *                          la operacion; no puede desactivarse a si mismo
     */
    public Usuario establecerEstado(
            Integer id,
            String estado,
            String correoSolicitante) {

        if (estado == null || !List.of("activo", "inactivo").contains(estado)) {
            throw new IllegalArgumentException(
                    "El estado debe ser activo o inactivo."
            );
        }

        Usuario usuario = buscarPorId(id);

        if ("inactivo".equals(estado)
                && usuario.getCorreo().equalsIgnoreCase(correoSolicitante)) {
            throw new IllegalArgumentException(
                    "No puedes desactivar tu propia cuenta."
            );
        }

        usuario.setEstado(estado);

        return usuarioRepository.save(usuario);
    }

    @Transactional(readOnly = true)
    public List<Empresa> listarEmpresasActivas() {
        return empresaRepository.findAll().stream()
                .filter(empresa ->
                        empresa.getEstado() == Empresa.EstadoEmpresa.activo
                )
                .toList();
    }

    public Usuario registrarUsuario(
            Usuario usuario,
            String password,
            Integer empresaId) {

        validarDatos(usuario, password, null);

        // Se guardan los mismos valores que se validaron (sin espacios)
        usuario.setNombres(usuario.getNombres().trim());
        usuario.setApellidos(usuario.getApellidos().trim());
        usuario.setCorreo(usuario.getCorreo().trim());

        usuario.setPassword(passwordEncoder.encode(password));

        asignarEmpresa(usuario, empresaId);

        Usuario guardado = usuarioRepository.saveAndFlush(usuario);

        // fecha_registro la asigna MariaDB; se recarga para devolverla
        entityManager.refresh(guardado);

        return guardado;
    }

    public Usuario actualizarUsuario(
            Integer id,
            Usuario datos,
            String nuevaPassword,
            Integer empresaId) {

        Usuario usuario = buscarPorId(id);

        validarDatos(datos, nuevaPassword, id);

        usuario.setNombres(datos.getNombres().trim());
        usuario.setApellidos(datos.getApellidos().trim());
        usuario.setCorreo(datos.getCorreo().trim());
        usuario.setRol(datos.getRol());
        usuario.setEstado(datos.getEstado());

        if (nuevaPassword != null && !nuevaPassword.isBlank()) {
            usuario.setPassword(
                    passwordEncoder.encode(nuevaPassword)
            );
        }

        asignarEmpresa(usuario, empresaId);

        return usuarioRepository.save(usuario);
    }

    private void validarDatos(
            Usuario usuario,
            String password,
            Integer idActual) {

        if (usuario.getNombres() == null
                || usuario.getNombres().isBlank()) {
            throw new IllegalArgumentException(
                    "Los nombres son obligatorios."
            );
        }

        if (usuario.getApellidos() == null
                || usuario.getApellidos().isBlank()) {
            throw new IllegalArgumentException(
                    "Los apellidos son obligatorios."
            );
        }

        if (usuario.getCorreo() == null
                || usuario.getCorreo().isBlank()) {
            throw new IllegalArgumentException(
                    "El correo electrónico es obligatorio."
            );
        }

        String correo = usuario.getCorreo().trim();

        if (!correo.matches(
                "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException(
                    "El correo electrónico no tiene un formato válido."
            );
        }

        if (idActual == null) {
            if (usuarioRepository.existsByCorreo(correo)) {
                throw new DatoDuplicadoException(
                        "Ya existe un usuario con ese correo."
                );
            }
        } else if (usuarioRepository.existsByCorreoAndIdNot(
                correo, idActual)) {
            throw new DatoDuplicadoException(
                    "Ese correo ya pertenece a otro usuario."
            );
        }

        if (usuario.getRol() == null
                || !List.of(
                        "admin",
                        "admin_empresa",
                        "empleado"
                ).contains(usuario.getRol())) {
            throw new IllegalArgumentException(
                    "El rol seleccionado no es válido."
            );
        }

        if (usuario.getEstado() == null
                || !List.of("activo", "inactivo")
                .contains(usuario.getEstado())) {
            throw new IllegalArgumentException(
                    "El estado seleccionado no es válido."
            );
        }

        if (idActual == null
                && (password == null || password.isBlank())) {
            throw new IllegalArgumentException(
                    "La contraseña es obligatoria."
            );
        }

        if (password != null && !password.isBlank()
                && password.length() < 8) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener al menos 8 caracteres."
            );
        }
    }

    private void asignarEmpresa(
            Usuario usuario,
            Integer empresaId) {

        boolean requiereEmpresa =
                !"admin".equals(usuario.getRol());

        if (empresaId == null) {
            if (requiereEmpresa) {
                throw new IllegalArgumentException(
                        "Debe seleccionar una empresa para este rol."
                );
            }

            usuario.setEmpresa(null);
            return;
        }

        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "La empresa seleccionada no existe."
                        )
                );

        if (empresa.getEstado() != Empresa.EstadoEmpresa.activo) {
            throw new IllegalArgumentException(
                    "No se pueden asignar usuarios a empresas inactivas."
            );
        }

        usuario.setEmpresa(empresa);
    }
}
