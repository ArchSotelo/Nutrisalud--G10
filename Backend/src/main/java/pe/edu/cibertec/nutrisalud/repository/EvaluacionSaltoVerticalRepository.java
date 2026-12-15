package pe.edu.cibertec.nutrisalud.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;

public interface EvaluacionSaltoVerticalRepository extends JpaRepository<EvaluacionSaltoVertical, Long> {
    List<EvaluacionSaltoVertical> findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(Long idTrabajador);

    @Query("select e from EvaluacionSaltoVertical e join fetch e.trabajador order by e.fechaEvaluacion desc, e.id desc")
    List<EvaluacionSaltoVertical> listarRecientes(Pageable limite);

    @Query("""
            select e from EvaluacionSaltoVertical e join fetch e.trabajador t
            where (:idEmpresa is null or t.empresa.id = :idEmpresa)
                and (:idTrabajador is null or t.id = :idTrabajador)
                and (:desde is null or e.fechaEvaluacion >= :desde)
                and (:hastaExclusiva is null or e.fechaEvaluacion < :hastaExclusiva)
            order by e.fechaEvaluacion desc, e.id desc
            """)
    List<EvaluacionSaltoVertical> filtrarEvaluaciones(@Param("idEmpresa") Long idEmpresa,
            @Param("idTrabajador") Long idTrabajador,
            @Param("desde") LocalDateTime desde, @Param("hastaExclusiva") LocalDateTime hastaExclusiva);
}
