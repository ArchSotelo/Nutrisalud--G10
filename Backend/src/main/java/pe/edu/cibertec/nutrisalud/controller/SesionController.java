package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.SesionResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Sesión")
public class SesionController {
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf() {
        // El filtro de Spring Security entrega la cookie XSRF-TOKEN.
    }

    @GetMapping("/me")
    public SesionResponseDTO consultar(@Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario) {
        return SesionResponseDTO.de(usuario);
    }
}
