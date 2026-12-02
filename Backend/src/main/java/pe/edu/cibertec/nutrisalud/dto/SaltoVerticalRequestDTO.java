package pe.edu.cibertec.nutrisalud.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record SaltoVerticalRequestDTO(
        @NotNull @Positive Long idTrabajador,
        @NotNull @Positive Long idUsuario,
        @NotNull @DecimalMin("30") @DecimalMax("300")
        @Digits(integer = 3, fraction = 2) BigDecimal masaKg,
        @NotNull @Positive @DecimalMax("350")
        @Digits(integer = 3, fraction = 2) BigDecimal alcancePieCm,
        @NotNull @Positive @DecimalMax("350")
        @Digits(integer = 3, fraction = 2) BigDecimal alcanceSaltoCm,
        @Size(max = 1000) String observaciones) {
}
