package pe.edu.cibertec.nutrisalud.dto;

import java.util.List;
import pe.edu.cibertec.nutrisalud.entity.TipoDocumento;

public record SugerenciasTrabajadoresResponseDTO(
        List<Opcion> trabajadores, int pagina, int totalPaginas, long totalTrabajadores) {

    public record Opcion(Long idTrabajador, Long idEmpresa, String nombres, String apellidos,
                         TipoDocumento tipoDocumento, String nroDocumento, String empresa) {
    }
}
