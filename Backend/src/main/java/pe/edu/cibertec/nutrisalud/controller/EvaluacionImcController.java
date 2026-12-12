package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;
import pe.edu.cibertec.nutrisalud.service.EvaluacionImcService;

@RestController
@RequestMapping("/api/evaluaciones-imc")
@Tag(name = "Evaluaciones de IMC")
public class EvaluacionImcController {
    private final EvaluacionImcService servicio;

    public EvaluacionImcController(EvaluacionImcService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/recientes")
    public List<EvaluacionImcResponseDTO> listarRecientes() {
        return servicio.listarRecientes();
    }

    @GetMapping("/{id}")
    public EvaluacionImcResponseDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
    }

    @GetMapping("/trabajador/{idTrabajador}")
    public List<EvaluacionImcResponseDTO> listarHistorial(@PathVariable Long idTrabajador) {
        return servicio.listarHistorial(idTrabajador);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EvaluacionImcResponseDTO registrar(
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody EvaluacionImcRequestDTO solicitud) {
        return servicio.registrar(usuario.getIdUsuario(), solicitud);
    }
}
