package com.sah.service;

import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.RecursoNoEncontradoException;
import com.sah.model.CompraPlan;
import com.sah.model.Empresa;
import com.sah.model.Plan;
import com.sah.model.Usuario;
import com.sah.notificacion.PlanAsignadoEvento;
import com.sah.repository.CompraPlanRepository;
import com.sah.repository.EmpresaRepository;
import com.sah.repository.PlanRepository;
import com.sah.repository.UsuarioRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Planes de capacitación de las empresas.
 *
 * La empresa elige su plan en la página pública (formulario de contacto).
 * El equipo de SAH revisa la solicitud, registra la empresa y le asigna
 * el plan desde la página Empresas. El administrador de empresa solo ve
 * su plan ("Mi plan"); no compra nada desde la plataforma.
 *
 * Reglas (en el servidor, no solo en la página):
 * - Solo asigna un administrador general (rol admin) activo.
 * - La empresa debe existir y estar activa; el plan debe estar activo.
 * - El plan debe admitir los estudiantes activos que ya tiene la empresa.
 * - Al guardar, se avisa por correo a la empresa (después del commit).
 */
@Service
@Transactional(readOnly = true)
public class PlanService {

    private static final String ROL_ADMIN = "admin";
    private static final String ROL_ESTUDIANTE = "empleado";
    private static final String ACTIVO = "activo";

    private final PlanRepository planRepository;
    private final CompraPlanRepository compraPlanRepository;
    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;
    private final ApplicationEventPublisher eventos;

    public PlanService(
            PlanRepository planRepository,
            CompraPlanRepository compraPlanRepository,
            UsuarioRepository usuarioRepository,
            EmpresaRepository empresaRepository,
            ApplicationEventPublisher eventos) {

        this.planRepository = planRepository;
        this.compraPlanRepository = compraPlanRepository;
        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.eventos = eventos;
    }

    /** Planes disponibles, del más económico al más completo. */
    public List<Plan> listarPlanesActivos() {
        return planRepository.findByEstadoOrderByPrecioAsc(Plan.EstadoPlan.activo);
    }

    public Plan buscarPlanActivo(Integer planId) {
        return planRepository.findById(planId)
                .filter(p -> p.getEstado() == Plan.EstadoPlan.activo)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Ese plan no está disponible."));
    }

    /** Plan vigente de la empresa (el último asignado que aún no vence). */
    public Optional<CompraPlan> planVigente(Integer empresaId) {
        if (empresaId == null) {
            return Optional.empty();
        }
        LocalDate hoy = LocalDate.now();
        return ultimoPlan(empresaId).filter(compra -> compra.estaVigente(hoy));
    }

    /** Último plan asignado a la empresa, vigente o vencido. */
    public Optional<CompraPlan> ultimoPlan(Integer empresaId) {
        return empresaId == null
                ? Optional.empty()
                : compraPlanRepository.findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresaId);
    }

    /** Último plan de cada empresa (id de empresa -> plan), para la página Empresas. */
    public Map<Integer, CompraPlan> ultimaCompraPorEmpresa() {
        Map<Integer, CompraPlan> porEmpresa = new LinkedHashMap<>();
        for (CompraPlan compra : compraPlanRepository.findAllByOrderByFechaCompraDescIdDesc()) {
            porEmpresa.putIfAbsent(compra.getEmpresa().getId(), compra);
        }
        return porEmpresa;
    }

    /** Estudiantes activos de la empresa (para saber si caben en el plan). */
    public long estudiantesActivos(Integer empresaId) {
        return empresaId == null ? 0
                : usuarioRepository.countByEmpresa_IdAndRolAndEstado(empresaId, ROL_ESTUDIANTE, ACTIVO);
    }

    /**
     * El administrador general asigna un plan a una empresa, con la
     * vigencia del plan contada desde hoy. Reemplaza al plan anterior.
     *
     * @param correoAdmin correo del usuario autenticado
     * @throws AccesoDenegadoException     si no es un administrador general activo
     * @throws RecursoNoEncontradoException si la empresa no existe
     * @throws IllegalArgumentException    si la empresa está inactiva, el plan
     *                                     no está disponible o no alcanza
     */
    @Transactional
    public CompraPlan asignar(String correoAdmin, Integer empresaId, Integer planId) {

        Usuario admin = usuarioRepository.findByCorreo(correoAdmin)
                .filter(u -> ROL_ADMIN.equals(u.getRol()))
                .filter(u -> ACTIVO.equals(u.getEstado()))
                .orElseThrow(() -> new AccesoDenegadoException(
                        "Solo el administrador de SAH puede asignar planes."));

        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
        if (empresa.getEstado() != Empresa.EstadoEmpresa.activo) {
            throw new IllegalArgumentException(
                    "La empresa " + empresa.getNombre() + " está inactiva; actívala antes de asignarle un plan.");
        }

        if (planId == null) {
            throw new IllegalArgumentException("Elige el plan que vas a asignar.");
        }
        Plan plan = buscarPlanActivo(planId);

        long estudiantes = estudiantesActivos(empresa.getId());
        if (!plan.esIlimitado() && estudiantes > plan.getMaxEstudiantes()) {
            throw new IllegalArgumentException(empresa.getNombre() + " tiene " + estudiantes
                    + " estudiantes activos y el plan " + plan.getNombre()
                    + " admite hasta " + plan.getMaxEstudiantes() + ". Elige un plan más amplio.");
        }

        CompraPlan compra = new CompraPlan();
        compra.setEmpresa(empresa);
        compra.setPlan(plan);
        compra.setRegistradoPor(admin);
        compra.setValor(plan.getPrecio());
        compra.setVigenteHasta(LocalDate.now().plusMonths(plan.getDuracionMeses()));

        CompraPlan guardada = compraPlanRepository.save(compra);

        eventos.publishEvent(new PlanAsignadoEvento(
                empresa.getNombre(),
                empresa.getCorreo(),
                plan.getNombre(),
                plan.getMaxEstudiantes(),
                guardada.getVigenteHasta()
        ));

        return guardada;
    }
}
