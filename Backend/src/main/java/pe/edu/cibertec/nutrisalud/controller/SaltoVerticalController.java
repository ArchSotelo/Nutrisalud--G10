package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;
import pe.edu.cibertec.nutrisalud.service.SaltoVerticalService;

@RestController
@RequestMapping("/api/evaluaciones-salto-vertical")
@Tag(name = "Evaluaciones de salto vertical")
public class SaltoVerticalController {
    private final SaltoVerticalService servicio;

    public SaltoVerticalController(SaltoVerticalService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/{id}")
    public SaltoVerticalResponseDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaltoVerticalResponseDTO registrar(
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody SaltoVerticalRequestDTO solicitud) {
        return servicio.registrar(usuario.getIdUsuario(), solicitud);
    }
}
