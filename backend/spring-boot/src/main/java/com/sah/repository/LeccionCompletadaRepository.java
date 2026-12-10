package com.sah.repository;

import com.sah.model.LeccionCompletada;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;

@Repository
public interface LeccionCompletadaRepository extends JpaRepository<LeccionCompletada, Integer> {

    boolean existsByUsuarioIdAndLeccionId(Integer usuarioId, Integer leccionId);

    // Lecciones terminadas por un grupo de estudiantes (consola de la empresa)
    List<LeccionCompletada> findByUsuarioIdIn(Collection<Integer> usuarioIds);

    // Ids de las lecciones (entre las dadas) que el estudiante ya terminó
    @Query("select l.leccionId from LeccionCompletada l "
            + "where l.usuarioId = :usuarioId and l.leccionId in :lecciones")
    Set<Integer> idsCompletadas(@Param("usuarioId") Integer usuarioId,
                                @Param("lecciones") Collection<Integer> lecciones);
}
