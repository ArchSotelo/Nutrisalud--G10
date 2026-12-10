package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.UsuarioAccesoRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioAltaRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioEdicionRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.UsuarioResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;
import pe.edu.cibertec.nutrisalud.service.UsuarioService;

@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Usuarios")
public class UsuarioController {
    private final UsuarioService servicio;

    public UsuarioController(UsuarioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<UsuarioResponseDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public UsuarioResponseDTO consultar(@PathVariable @Positive Long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponseDTO crear(@Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado admin,
            @Valid @RequestBody UsuarioAltaRequestDTO solicitud) {
        return servicio.crear(admin.getIdUsuario(), solicitud);
    }

    @PutMapping("/{id}/acceso")
    public UsuarioResponseDTO actualizarAcceso(@Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado admin,
            @PathVariable @Positive Long id, @Valid @RequestBody UsuarioAccesoRequestDTO solicitud) {
        return servicio.actualizarAcceso(admin.getIdUsuario(), id, solicitud);
    }

    @PutMapping("/{id}")
    public UsuarioResponseDTO editar(@Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado admin,
            @PathVariable @Positive Long id, @Valid @RequestBody UsuarioEdicionRequestDTO solicitud) {
        return servicio.editar(admin.getIdUsuario(), id, solicitud);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado admin,
            @PathVariable @Positive Long id) {
        servicio.eliminar(admin.getIdUsuario(), id);
    }
}
