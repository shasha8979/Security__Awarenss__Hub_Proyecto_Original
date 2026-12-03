
package com.sah.service;

import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.DatoDuplicadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.Empresa;
import com.sah.model.Usuario;
import com.sah.notificacion.CuentaCreadaEvento;
import com.sah.notificacion.UsuarioRegistradoEvento;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;

import org.springframework.context.ApplicationEventPublisher;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class UsuarioService {

    /** Rol interno del estudiante (en pantalla se muestra "Estudiante"). */
    public static final String ROL_ESTUDIANTE = "empleado";
    public static final String ROL_ADMIN_EMPRESA = "admin_empresa";

    public static final String SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES =
            "Solo un administrador de empresa puede crear estudiantes.";

    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher eventos;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            EmpresaRepository empresaRepository,
            PasswordEncoder passwordEncoder,
            EntityManager entityManager,
            ApplicationEventPublisher eventos) {

        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
        this.eventos = eventos;
    }

    /**
     * Cuenta recién creada. claveTemporal tiene la contraseña generada
     * (para mostrarla una sola vez a quien la creó) o null si quien creó
     * la cuenta escribió la contraseña.
     */
    public record CuentaNueva(Usuario usuario, String claveTemporal) {

        public boolean tieneClaveTemporal() {
            return claveTemporal != null;
        }

        @Override
        public String toString() {
            return "CuentaNueva[correo=" + usuario.getCorreo() + "]";
        }
    }

    /**
     * Pone la contraseña de una cuenta nueva. Si no se escribió ninguna,
     * genera una temporal y marca la cuenta para que la persona cree su
     * contraseña personal al primer ingreso.
     *
     * @return la contraseña temporal generada, o null si se usó la escrita
     */
    private String ponerClaveInicial(Usuario usuario, String password) {
        boolean generar = password == null || password.isBlank();
        String clave = generar ? ClaveTemporal.generar() : password;
        usuario.setPassword(passwordEncoder.encode(clave));
        usuario.setDebeCambiarClave(generar);
        return generar ? clave : null;
    }

    /**
     * Correo para la cuenta nueva, que NotificacionCorreoListener envía
     * después del commit (si el registro falla, no sale ningún correo):
     * - con contraseña temporal: bienvenida con la clave (igual que el CSV);
     * - con contraseña escrita por quien la creó: aviso sin la clave.
     */
    private void avisarCuentaCreada(Usuario usuario, String claveTemporal) {
        if (claveTemporal != null) {
            eventos.publishEvent(new UsuarioRegistradoEvento(
                    usuario.getCorreo(), usuario.getNombres(), claveTemporal));
            return;
        }
        eventos.publishEvent(new CuentaCreadaEvento(
                usuario.getCorreo(),
                usuario.getNombres(),
                CuentaCreadaEvento.nombreRol(usuario.getRol()),
                usuario.getEmpresa() != null ? usuario.getEmpresa().getNombre() : null
        ));
    }

    /** true si la persona aún tiene la contraseña temporal (la consulta MainLayout). */
    @Transactional(readOnly = true)
    public boolean debeCambiarClave(String correo) {
        return usuarioRepository.findByCorreo(correo)
                .map(Usuario::isDebeCambiarClave)
                .orElse(false);
    }

    /**
     * La persona que inició sesión crea su contraseña personal (primer
     * ingreso con la temporal, o cuando quiera cambiarla).
     */
    public void cambiarMiClave(String correo, String nueva, String confirmacion) {

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No existe un usuario con el correo " + correo + "."));

        if (nueva == null || nueva.length() < 8 || nueva.length() > 72) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener entre 8 y 72 caracteres.");
        }

        if (!nueva.equals(confirmacion)) {
            throw new IllegalArgumentException("Las contraseñas no coinciden.");
        }

        if (passwordEncoder.matches(nueva, usuario.getPassword())) {
            throw new IllegalArgumentException(
                    "La nueva contraseña debe ser distinta de la temporal.");
        }

        usuario.setPassword(passwordEncoder.encode(nueva));
        usuario.setDebeCambiarClave(false);
        usuarioRepository.save(usuario);
    }

    @Transactional(readOnly = true)
    public List<Usuario> listarUsuarios() {
        return usuarioRepository.findAll();
    }

    /** Usuario que inició sesión, con su empresa cargada (la usan las vistas). */
    @Transactional(readOnly = true)
    public Usuario buscarPorCorreo(String correo) {
        return usuarioRepository.findConEmpresaByCorreo(correo)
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

    /**
     * Registra administradores del sistema y administradores de empresa.
     *
     * Los estudiantes (rol "empleado") NO se crean aquí: solo los crea un
     * administrador de empresa con {@link #registrarEstudiante}. Si alguien
     * lo intenta por este camino (incluido el administrador del sistema)
     * se responde 403.
     */
    public Usuario registrarUsuario(
            Usuario usuario,
            String password,
            Integer empresaId) {
        return crearUsuario(usuario, password, empresaId).usuario();
    }

    /**
     * Igual que {@link #registrarUsuario}, pero devuelve también la
     * contraseña temporal si se generó (password vacía).
     */
    public CuentaNueva crearUsuario(
            Usuario usuario,
            String password,
            Integer empresaId) {

        if (ROL_ESTUDIANTE.equals(usuario.getRol())) {
            throw new AccesoDenegadoException(SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES);
        }

        validarDatos(usuario, password, null);

        // Se guardan los mismos valores que se validaron (sin espacios)
        usuario.setNombres(usuario.getNombres().trim());
        usuario.setApellidos(usuario.getApellidos().trim());
        usuario.setCorreo(usuario.getCorreo().trim());

        String claveTemporal = ponerClaveInicial(usuario, password);

        asignarEmpresa(usuario, empresaId);

        Usuario guardado = usuarioRepository.saveAndFlush(usuario);

        // fecha_registro la asigna MariaDB; se recarga para devolverla
        entityManager.refresh(guardado);

        avisarCuentaCreada(guardado, claveTemporal);

        return new CuentaNueva(guardado, claveTemporal);
    }

    public Usuario actualizarUsuario(
            Integer id,
            Usuario datos,
            String nuevaPassword,
            Integer empresaId) {

        Usuario usuario = buscarPorId(id);

        // Convertir a otro usuario en estudiante equivale a crear uno:
        // tampoco se permite (solo el administrador de empresa crea estudiantes)
        if (ROL_ESTUDIANTE.equals(datos.getRol())
                && !ROL_ESTUDIANTE.equals(usuario.getRol())) {
            throw new AccesoDenegadoException(SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES);
        }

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

    /**
     * Un administrador de empresa registra un estudiante de SU empresa.
     *
     * Reglas (se aplican aquí, en el servidor, no solo en la página):
     * - Quien crea se busca en la base de datos por el correo de la sesión;
     *   si no es administrador de empresa activo: 403.
     * - El rol siempre es "empleado" (estudiante) y el estado "activo".
     * - La empresa es la del administrador que inició sesión; el formulario
     *   no la envía y, aunque la enviara, no se usaría.
     * - La contraseña se guarda cifrada con BCrypt.
     *
     * @param correoCreador correo del usuario autenticado (Authentication#getName)
     */
    public Usuario registrarEstudiante(
            Usuario datos,
            String password,
            String correoCreador) {
        return crearEstudiante(datos, password, correoCreador).usuario();
    }

    /**
     * Igual que {@link #registrarEstudiante}, pero devuelve también la
     * contraseña temporal si se generó (password vacía).
     */
    public CuentaNueva crearEstudiante(
            Usuario datos,
            String password,
            String correoCreador) {

        Usuario creador = usuarioRepository.findByCorreo(correoCreador)
                .orElseThrow(() -> new AccesoDenegadoException(
                        SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES));

        if (!ROL_ADMIN_EMPRESA.equals(creador.getRol())
                || !"activo".equals(creador.getEstado())) {
            throw new AccesoDenegadoException(SOLO_ADMIN_EMPRESA_CREA_ESTUDIANTES);
        }

        Empresa empresa = creador.getEmpresa();

        if (empresa == null) {
            throw new AccesoDenegadoException(
                    "Tu cuenta no tiene una empresa asignada; no puedes crear estudiantes.");
        }

        Usuario estudiante = new Usuario();
        estudiante.setNombres(datos.getNombres());
        estudiante.setApellidos(datos.getApellidos());
        estudiante.setCorreo(datos.getCorreo());
        estudiante.setRol(ROL_ESTUDIANTE);
        estudiante.setEstado("activo");

        validarDatos(estudiante, password, null);

        estudiante.setNombres(estudiante.getNombres().trim());
        estudiante.setApellidos(estudiante.getApellidos().trim());
        estudiante.setCorreo(estudiante.getCorreo().trim());
        String claveTemporal = ponerClaveInicial(estudiante, password);

        // Misma validación de empresa activa que el resto de usuarios
        asignarEmpresa(estudiante, empresa.getId());

        Usuario guardado = usuarioRepository.saveAndFlush(estudiante);
        entityManager.refresh(guardado);

        avisarCuentaCreada(guardado, claveTemporal);

        return new CuentaNueva(guardado, claveTemporal);
    }

    /** Estudiantes de la empresa del administrador de empresa que consulta. */
    @Transactional(readOnly = true)
    public List<Usuario> listarEstudiantesDeMiEmpresa(String correoAdminEmpresa) {
        Usuario admin = buscarPorCorreo(correoAdminEmpresa);

        if (!ROL_ADMIN_EMPRESA.equals(admin.getRol()) || admin.getEmpresa() == null) {
            throw new AccesoDenegadoException(
                    "Solo un administrador de empresa con empresa asignada puede consultar sus estudiantes.");
        }

        return usuarioRepository.findByEmpresa_IdAndRol(admin.getEmpresa().getId(), ROL_ESTUDIANTE);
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

        // Contraseña vacía al crear = se genera una temporal (ponerClaveInicial);
        // al editar = se conserva la actual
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
