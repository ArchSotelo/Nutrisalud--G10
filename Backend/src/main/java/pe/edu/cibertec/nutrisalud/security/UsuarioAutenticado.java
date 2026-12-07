package pe.edu.cibertec.nutrisalud.security;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

public class UsuarioAutenticado extends User {
    private final Long idUsuario;
    private final String correo;
    private final String rol;

    public UsuarioAutenticado(Long idUsuario, String username, String correo, String contrasenaHash,
            String rol, boolean activo) {
        super(username, contrasenaHash, activo, true, true, true,
                AuthorityUtils.createAuthorityList("ROLE_" + rol));
        this.idUsuario = idUsuario;
        this.correo = correo;
        this.rol = rol;
    }

    public Long getIdUsuario() {
        return idUsuario;
    }

    public String getCorreo() {
        return correo;
    }

    public String getRol() {
        return rol;
    }
}
