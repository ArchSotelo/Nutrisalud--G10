package pe.edu.cibertec.nutrisalud.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmacionCorreoRequestDTO(@NotBlank @Size(max = 254) @Email String destinatario) {}
