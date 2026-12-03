package com.sah.repository;

import com.sah.model.Pregunta;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PreguntaRepository extends JpaRepository<Pregunta, Integer> {

    // Preguntas de la evaluación con sus opciones (una sola consulta)
    @EntityGraph(attributePaths = {"opciones"})
    List<Pregunta> findByEvaluacionIdOrderByOrdenAsc(Integer evaluacionId);

    boolean existsByEvaluacionId(Integer evaluacionId);
}
