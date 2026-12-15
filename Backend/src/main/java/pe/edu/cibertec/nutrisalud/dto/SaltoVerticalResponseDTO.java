package pe.edu.cibertec.nutrisalud.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;

public record SaltoVerticalResponseDTO(
        Long idSalto, Long idTrabajador, Long idUsuario, Instant fechaEvaluacion,
        BigDecimal masaKg, BigDecimal alcancePieCm, BigDecimal alcanceSaltoCm,
        BigDecimal alturaSaltoCm, BigDecimal indicadorRendimiento, String observaciones,
        IdentificacionTrabajadorDTO trabajador) implements ResultadoEvaluacionDTO {

    @JsonProperty("unidadAlturaSalto")
    public String unidadAlturaSalto() {
        return "cm";
    }

    @JsonProperty("unidadIndicadorRendimiento")
    public String unidadIndicadorRendimiento() {
        return "W";
    }
}
