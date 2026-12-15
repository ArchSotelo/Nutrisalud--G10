package pe.edu.cibertec.nutrisalud.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.cibertec.nutrisalud.entity.TipoDocumento;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;

public interface TrabajadorRepository extends JpaRepository<Trabajador, Long> {
    List<Trabajador> findAllByNroDocumentoOrderByIdAsc(String nroDocumento);

    List<Trabajador> findAllByApellidosContainingOrderByIdAsc(String apellido);

    @EntityGraph(attributePaths = "empresa")
    @Query("""
            select t from Trabajador t
            where (:idEmpresa is null or t.empresa.id = :idEmpresa)
              and (upper(t.nroDocumento) like upper(:documento) escape '!'
                or t.apellidos like :apellido escape '!')
            """)
    Page<Trabajador> sugerir(@Param("documento") String documento, @Param("apellido") String apellido,
            @Param("idEmpresa") Long idEmpresa, Pageable pagina);

    boolean existsByTipoDocumentoAndNroDocumento(TipoDocumento tipoDocumento, String nroDocumento);

    boolean existsByTipoDocumentoAndNroDocumentoAndIdNot(
            TipoDocumento tipoDocumento, String nroDocumento, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trabajador t where t.id = :id")
    Optional<Trabajador> buscarConBloqueoDeEscritura(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select t from Trabajador t where t.id = :id")
    Optional<Trabajador> buscarConBloqueoDeLectura(@Param("id") Long id);

    @Modifying
    @Query("delete from Trabajador t where t.id = :id")
    int eliminarPorId(@Param("id") Long id);
}
