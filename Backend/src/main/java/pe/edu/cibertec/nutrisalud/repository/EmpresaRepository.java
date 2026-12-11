package pe.edu.cibertec.nutrisalud.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.cibertec.nutrisalud.entity.Empresa;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select empresa from Empresa empresa where empresa.id = :id")
    Optional<Empresa> buscarParaAsignarTrabajador(@Param("id") Long id);
}
