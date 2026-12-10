package pe.edu.cibertec.nutrisalud.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.cibertec.nutrisalud.dto.UsuarioAccesoRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioAltaRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioEdicionRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.Usuario;
import pe.edu.cibertec.nutrisalud.exception.GestionUsuarioException;
import pe.edu.cibertec.nutrisalud.repository.UsuarioRepository;
import pe.edu.cibertec.nutrisalud.security.AccesoUsuarioModificado;

@Service
public class UsuarioService {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher eventos;

    public UsuarioService(UsuarioRepository usuarios, PasswordEncoder encoder, ApplicationEventPublisher eventos) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.eventos = eventos;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponseDTO> listar() {
        return usuarios.findAll(Sort.by("id")).stream().map(UsuarioResponseDTO::de).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioResponseDTO consultar(Long idUsuario) {
        return usuarios.findById(idUsuario).map(UsuarioResponseDTO::de)
                .orElseThrow(this::usuarioNoEncontrado);
    }

    @Transactional
    public UsuarioResponseDTO crear(Long idAdmin, UsuarioAltaRequestDTO solicitud) {
        if (solicitud.contrasena().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new GestionUsuarioException(HttpStatus.BAD_REQUEST, "La contraseña admite como máximo 72 bytes");
        }

        String hash = encoder.encode(solicitud.contrasena());
        usuarios.findByIdAndRolAndEstadoTrue(idAdmin, "ADMIN")
                .orElseThrow(() -> new AccessDeniedException("Se requiere una cuenta administradora activa"));
        Usuario usuario = new Usuario(solicitud.nombres().strip(), solicitud.apellidos().strip(),
                solicitud.correo().strip(), solicitud.username().strip(), hash, solicitud.rol().name(), solicitud.estado());
        return guardar(usuario);
    }

    @Transactional
    public UsuarioResponseDTO editar(Long idAdmin, Long idUsuario, UsuarioEdicionRequestDTO solicitud) {
        Usuario usuario = buscarOtraCuentaAdministrable(idAdmin, idUsuario);
        String usernameAnterior = usuario.getUsername();
        String username = solicitud.username().strip();
        String correo = solicitud.correo().strip();
        String rol = solicitud.rol().name();
        if (!Objects.equals(usernameAnterior, username) || !usuario.getCorreo().equals(correo)
                || cambioDeAcceso(usuario, rol, solicitud.estado())) {
            eventos.publishEvent(new AccesoUsuarioModificado(usernameAnterior));
        }
        usuario.actualizarDatos(solicitud.nombres().strip(), solicitud.apellidos().strip(), correo, username);
        usuario.actualizarAcceso(rol, solicitud.estado());
        return guardar(usuario);
    }

    @Transactional
    public UsuarioResponseDTO actualizarAcceso(Long idAdmin, Long idUsuario, UsuarioAccesoRequestDTO solicitud) {
        Usuario usuario = buscarOtraCuentaAdministrable(idAdmin, idUsuario);
        String rol = solicitud.rol().name();
        boolean estado = solicitud.estado();
        if (cambioDeAcceso(usuario, rol, estado)) {
            usuario.actualizarAcceso(rol, estado);
            eventos.publishEvent(new AccesoUsuarioModificado(usuario.getUsername()));
        }

        return UsuarioResponseDTO.de(usuario);
    }

    @Transactional
    public void eliminar(Long idAdmin, Long idUsuario) {
        Usuario usuario = buscarOtraCuentaAdministrable(idAdmin, idUsuario);
        try {
            usuarios.delete(usuario);
            usuarios.flush();
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion
                    && restriccion.getErrorCode() == 1451) {
                throw new GestionUsuarioException(HttpStatus.CONFLICT,
                        "La cuenta tiene evaluaciones o auditorías asociadas. Puedes desactivarla desde Editar.");
            }
            throw excepcion;
        }
        eventos.publishEvent(new AccesoUsuarioModificado(usuario.getUsername()));
    }

    private Usuario buscarOtraCuentaAdministrable(Long idAdmin, Long idUsuario) {
        if (idAdmin.equals(idUsuario)) {
            throw new GestionUsuarioException(HttpStatus.CONFLICT, "No puedes editar el acceso ni eliminar tu propia cuenta");
        }

        // Bloquear ambas cuentas evita que dos administradores se desactiven entre sí al mismo tiempo.
        List<Usuario> cuentas = usuarios.buscarParaModificarAcceso(List.of(idAdmin, idUsuario));
        boolean adminActivo = cuentas.stream().anyMatch(cuenta -> cuenta.getId().equals(idAdmin)
                && cuenta.isEstado() && cuenta.getRol().equals("ADMIN"));
        if (!adminActivo) {
            throw new AccessDeniedException("Se requiere una cuenta administradora activa");
        }

        return cuentas.stream().filter(cuenta -> cuenta.getId().equals(idUsuario)).findFirst()
                .orElseThrow(this::usuarioNoEncontrado);
    }

    private GestionUsuarioException usuarioNoEncontrado() {
        return new GestionUsuarioException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
    }

    private boolean cambioDeAcceso(Usuario usuario, String rol, boolean estado) {
        return !rol.equals(usuario.getRol()) || estado != usuario.isEstado();
    }

    private UsuarioResponseDTO guardar(Usuario usuario) {
        try {
            return UsuarioResponseDTO.de(usuarios.saveAndFlush(usuario));
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion
                    && restriccion.getErrorCode() == 1062) {
                throw new GestionUsuarioException(HttpStatus.CONFLICT, "El nombre de usuario o el correo ya está registrado");
            }
            throw excepcion;
        }
    }
}
