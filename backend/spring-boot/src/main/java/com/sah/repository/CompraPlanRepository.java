package com.sah.repository;

import com.sah.model.CompraPlan;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompraPlanRepository extends JpaRepository<CompraPlan, Integer> {

    /** Última compra de la empresa (la que define su plan actual). */
    @EntityGraph(attributePaths = {"plan", "empresa"})
    Optional<CompraPlan> findFirstByEmpresa_IdOrderByFechaCompraDescIdDesc(Integer empresaId);

    /** Todas las compras con plan y empresa, para la página Empresas del administrador. */
    @EntityGraph(attributePaths = {"plan", "empresa"})
    List<CompraPlan> findAllByOrderByFechaCompraDescIdDesc();
}
