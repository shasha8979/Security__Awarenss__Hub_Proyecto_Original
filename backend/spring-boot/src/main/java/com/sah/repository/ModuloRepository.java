package com.sah.repository;

import com.sah.model.Modulo;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModuloRepository extends JpaRepository<Modulo, Integer> {

    // Módulos del curso con sus lecciones (una sola consulta)
    @EntityGraph(attributePaths = {"lecciones"})
    List<Modulo> findByCursoIdOrderByOrdenAsc(Integer cursoId);
}
