package pe.edu.cibertec.nutrisalud.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionImc;

public interface EvaluacionImcRepository extends JpaRepository<EvaluacionImc, Long> {
    List<EvaluacionImc> findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(Long idTrabajador);

    @Query("select e from EvaluacionImc e join fetch e.trabajador order by e.fechaEvaluacion desc, e.id desc")
    List<EvaluacionImc> listarRecientes(Pageable limite);

    @Query("""
            select e from EvaluacionImc e join fetch e.trabajador t
            where t.empresa.id = :idEmpresa
                and e.fechaEvaluacion >= :desde and e.fechaEvaluacion < :hastaExclusiva
            order by e.fechaEvaluacion desc, e.id desc
            """)
    List<EvaluacionImc> buscarPorEmpresaYPeriodo(@Param("idEmpresa") Long idEmpresa,
            @Param("desde") LocalDateTime desde, @Param("hastaExclusiva") LocalDateTime hastaExclusiva);
}
