package pe.edu.cibertec.nutrisalud.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

public record UsuarioAltaRequestDTO(
        @NotBlank @Size(max = 100) String nombres,
        @NotBlank @Size(max = 100) String apellidos,
        @NotBlank @Email @Size(max = 254) String correo,
        @NotBlank @Size(max = 80) String username,
        @NotBlank @Size(min = 8, max = 72)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String contrasena,
        @NotNull RolUsuario rol,
        @NotNull Boolean estado) {
}
