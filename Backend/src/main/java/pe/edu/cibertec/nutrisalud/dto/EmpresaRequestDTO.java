package pe.edu.cibertec.nutrisalud.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EmpresaRequestDTO(
        @NotBlank @Size(max = 150) String razonSocial,
        @NotBlank @Pattern(regexp = "[0-9]{11}", message = "El RUC debe tener 11 dígitos") String ruc,
        @Size(max = 100) String sector,
        @Size(max = 250) String direccion,
        @Size(max = 25) String telefono,
        @NotNull Boolean estado) {
}
