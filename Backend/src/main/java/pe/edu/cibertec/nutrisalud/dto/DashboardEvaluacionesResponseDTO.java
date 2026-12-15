package pe.edu.cibertec.nutrisalud.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardEvaluacionesResponseDTO<T extends ResultadoEvaluacionDTO>(
        Long idEmpresa, Long idTrabajador, TipoEvaluacion tipo, LocalDate desde, LocalDate hasta,
        int totalEvaluaciones, int totalTrabajadores, BigDecimal promedioUltimoResultado,
        @ArraySchema(schema = @Schema(oneOf = {EvaluacionImcResponseDTO.class, SaltoVerticalResponseDTO.class}))
        List<T> evaluaciones) {

    public enum TipoEvaluacion {
        AMBAS, IMC, SALTO_VERTICAL
    }
}
