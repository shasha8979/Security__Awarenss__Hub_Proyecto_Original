package com.sah.repository;

import com.sah.model.Pregunta;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PreguntaRepository extends JpaRepository<Pregunta, Integer> {

    // Preguntas de la evaluación con sus opciones (una sola consulta)
    @EntityGraph(attributePaths = {"opciones"})
    List<Pregunta> findByEvaluacionIdOrderByOrdenAsc(Integer evaluacionId);

    boolean existsByEvaluacionId(Integer evaluacionId);

    long countByEvaluacionId(Integer evaluacionId);

    // Preguntas sin opciones, para reordenar
    List<Pregunta> findByEvaluacionIdOrderByOrdenAscIdAsc(Integer evaluacionId);

    // Último orden usado en la evaluación (0 si no tiene preguntas)
    @Query("select coalesce(max(p.orden), 0) from Pregunta p where p.evaluacionId = :evaluacionId")
    int maxOrden(@Param("evaluacionId") Integer evaluacionId);

    // [evaluacionId, total de preguntas] de todas las evaluaciones
    @Query("select p.evaluacionId, count(p) from Pregunta p group by p.evaluacionId")
    List<Object[]> contarPorEvaluacion();
}
