package pe.edu.cibertec.nutrisalud.dto;

import pe.edu.cibertec.nutrisalud.entity.Usuario;

public record UsuarioResponseDTO(Long idUsuario, String nombres, String apellidos,
        String correo, String username, String rol, boolean estado) {

    public static UsuarioResponseDTO de(Usuario usuario) {
        return new UsuarioResponseDTO(usuario.getId(), usuario.getNombres(), usuario.getApellidos(),
                usuario.getCorreo(), usuario.getUsername(), usuario.getRol(), usuario.isEstado());
    }
}
