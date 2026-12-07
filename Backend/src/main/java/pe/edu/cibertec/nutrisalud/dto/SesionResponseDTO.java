package pe.edu.cibertec.nutrisalud.dto;

import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;

public record SesionResponseDTO(Long idUsuario, String username, String correo, String rol) {
    public static SesionResponseDTO de(UsuarioAutenticado usuario) {
        return new SesionResponseDTO(usuario.getIdUsuario(), usuario.getUsername(), usuario.getCorreo(),
                usuario.getRol());
    }
}
