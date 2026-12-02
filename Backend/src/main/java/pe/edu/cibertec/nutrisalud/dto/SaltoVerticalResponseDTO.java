package pe.edu.cibertec.nutrisalud.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SaltoVerticalResponseDTO(
        Long idSalto, Long idTrabajador, Long idUsuario, Instant fechaEvaluacion,
        BigDecimal masaKg, BigDecimal alcancePieCm, BigDecimal alcanceSaltoCm,
        BigDecimal alturaSaltoCm, BigDecimal indicadorRendimiento, String observaciones) {
}
