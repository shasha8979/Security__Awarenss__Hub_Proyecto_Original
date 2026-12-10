package com.sah.service;

import com.sah.dto.PagoTarjetaDTO;
import com.sah.exception.AccesoDenegadoException;
import com.sah.exception.PagoInvalidoException;
import com.sah.model.CompraPlan;
import com.sah.model.Empresa;
import com.sah.model.Plan;
import com.sah.model.Usuario;
import com.sah.notificacion.PlanAdquiridoEvento;
import com.sah.repository.CompraPlanRepository;
import com.sah.repository.PlanRepository;
import com.sah.repository.UsuarioRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Planes de capacitación y su compra por parte de las empresas.
 *
 * Reglas (en el servidor, no solo en la página):
 * - Solo compra un administrador de empresa activo, para SU empresa
 *   (se toma de su cuenta, nunca del formulario).
 * - El plan debe estar activo y admitir los estudiantes activos que ya
 *   tiene la empresa.
 * - Pago simulado: la tarjeta se valida (Visa/Mastercard, Luhn,
 *   vencimiento, CVV) y solo se guardan la marca y los últimos 4 dígitos.
 * - Al guardar, se avisa por correo al equipo de SAH (después del commit).
 */
@Service
@Transactional(readOnly = true)
public class PlanService {

    private static final String ROL_ADMIN_EMPRESA = "admin_empresa";
    private static final String ROL_ESTUDIANTE = "empleado";
    private static final String ACTIVO = "activo";

    private final PlanRepository planRepository;
    private final CompraPlanRepository compraPlanRepository;
    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventos;

    public PlanService(
            PlanRepository planRepository,
            CompraPlanRepository compraPlanRepository,
            UsuarioRepository usuarioRepository,
            ApplicationEventPublisher eventos) {

        this.planRepository = planRepository;
        this.compraPlanRepository = compraPlanRepository;
        this.usuarioRepository = usuarioRepository;
        this.eventos = eventos;
    }

    /** Planes que se pueden comprar, del más económico al más completo. */
    public List<Plan> listarPlanesActivos() {
        return planRepository.findByEstadoOrderByPrecioAsc(Plan.EstadoPlan.activo);
    }

    public Plan buscarPlanActivo(Integer planId) {
        return planRepository.findById(planId)
                .filter(p -> p.getEstado() == Plan.EstadoPlan.activo)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Ese plan no está disponible."));
    }

    /** Plan vigente de la empresa (la última compra que aún no vence). */
    public Optional<CompraPlan> planVigente(Integer empresaId) {
        if (empresaId == null) {
            return Optional.empty();
        }
        LocalDate hoy = LocalDate.now();
        return compraPlanRepository.findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(empresaId)
                .filter(compra -> compra.estaVigente(hoy));
    }

    /** Última compra de cada empresa (id de empresa -> compra), para la página Empresas. */
    public Map<Integer, CompraPlan> ultimaCompraPorEmpresa() {
        Map<Integer, CompraPlan> porEmpresa = new LinkedHashMap<>();
        for (CompraPlan compra : compraPlanRepository.findAllByOrderByFechaCompraDescIdDesc()) {
            porEmpresa.putIfAbsent(compra.getEmpresa().getId(), compra);
        }
        return porEmpresa;
    }

    /** Estudiantes activos de la empresa (para mostrar si caben en cada plan). */
    public long estudiantesActivos(Integer empresaId) {
        return empresaId == null ? 0
                : usuarioRepository.countByEmpresa_IdAndRolAndEstado(empresaId, ROL_ESTUDIANTE, ACTIVO);
    }

    /**
     * El administrador de empresa compra un plan con pago simulado.
     *
     * @param correoComprador correo del usuario autenticado
     * @throws AccesoDenegadoException si no es un administrador de empresa activo
     * @throws PagoInvalidoException   si la tarjeta no pasa la validación
     * @throws IllegalArgumentException si el plan no está disponible o no alcanza
     */
    @Transactional
    public CompraPlan comprar(String correoComprador, Integer planId, PagoTarjetaDTO pago) {

        Usuario comprador = usuarioRepository.findByCorreo(correoComprador)
                .filter(u -> ROL_ADMIN_EMPRESA.equals(u.getRol()))
                .filter(u -> ACTIVO.equals(u.getEstado()))
                .orElseThrow(() -> new AccesoDenegadoException(
                        "Solo el administrador de una empresa puede adquirir planes."));

        Empresa empresa = comprador.getEmpresa();
        if (empresa == null) {
            throw new AccesoDenegadoException(
                    "Tu cuenta no tiene una empresa asignada; no puedes adquirir planes.");
        }
        if (empresa.getEstado() != Empresa.EstadoEmpresa.activo) {
            throw new IllegalArgumentException("Tu empresa está inactiva; comunícate con SAH.");
        }

        Plan plan = buscarPlanActivo(planId);

        long estudiantes = estudiantesActivos(empresa.getId());
        if (!plan.esIlimitado() && estudiantes > plan.getMaxEstudiantes()) {
            throw new IllegalArgumentException("Tu empresa tiene " + estudiantes
                    + " estudiantes activos y el plan " + plan.getNombre()
                    + " admite hasta " + plan.getMaxEstudiantes() + ". Elige un plan más amplio.");
        }

        TarjetaValidador.Resultado tarjeta = TarjetaValidador.validar(pago, YearMonth.now());
        if (!tarjeta.esValida()) {
            throw new PagoInvalidoException(tarjeta.errores());
        }

        CompraPlan compra = new CompraPlan();
        compra.setEmpresa(empresa);
        compra.setPlan(plan);
        compra.setComprador(comprador);
        compra.setTitular(pago.titular().trim());
        // Solo marca y últimos 4 dígitos: el número completo y el CVV se descartan
        compra.setMarcaTarjeta(tarjeta.tarjeta().marca());
        compra.setUltimosDigitos(tarjeta.tarjeta().ultimosDigitos());
        compra.setValor(plan.getPrecio());
        compra.setVigenteHasta(LocalDate.now().plusMonths(plan.getDuracionMeses()));

        CompraPlan guardada = compraPlanRepository.save(compra);

        eventos.publishEvent(new PlanAdquiridoEvento(
                empresa.getNombre(),
                empresa.getNit(),
                plan.getNombre(),
                guardada.getValor(),
                comprador.getNombres() + " " + comprador.getApellidos(),
                comprador.getCorreo(),
                guardada.getMarcaTarjeta().etiqueta(),
                guardada.getUltimosDigitos(),
                guardada.getFechaCompra(),
                guardada.getVigenteHasta()
        ));

        return guardada;
    }
}
