package pe.edu.cibertec.nutrisalud.dto;

import jakarta.validation.constraints.*;

public record UsuarioEdicionRequestDTO(
        @NotBlank @Size(max = 100) String nombres,
        @NotBlank @Size(max = 100) String apellidos,
        @NotBlank @Email @Size(max = 254) String correo,
        @NotBlank @Size(max = 80) String username,
        @NotNull RolUsuario rol,
        @NotNull Boolean estado) {
}
