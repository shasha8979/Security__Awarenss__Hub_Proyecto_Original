package com.sah.repository;

import com.sah.model.IntentoEvaluacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface IntentoEvaluacionRepository extends JpaRepository<IntentoEvaluacion, Integer> {

    // Historial del estudiante en una evaluación, el más reciente primero
    List<IntentoEvaluacion> findByUsuarioIdAndEvaluacionIdOrderByFechaDescIdDesc(
            Integer usuarioId, Integer evaluacionId);

    // Intentos de un grupo de estudiantes (consola de la empresa)
    List<IntentoEvaluacion> findByUsuarioIdIn(Collection<Integer> usuarioIds);
}
