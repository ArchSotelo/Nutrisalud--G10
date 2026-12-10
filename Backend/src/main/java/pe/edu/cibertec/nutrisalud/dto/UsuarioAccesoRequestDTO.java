package pe.edu.cibertec.nutrisalud.dto;

import jakarta.validation.constraints.NotNull;

public record UsuarioAccesoRequestDTO(@NotNull RolUsuario rol, @NotNull Boolean estado) {
}
