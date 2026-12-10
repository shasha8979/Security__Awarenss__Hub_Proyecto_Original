package com.sah.repository;

import com.sah.model.Plan;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlanRepository extends JpaRepository<Plan, Integer> {

    List<Plan> findByEstadoOrderByPrecioAsc(Plan.EstadoPlan estado);
}
