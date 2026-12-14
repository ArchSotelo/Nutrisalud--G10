package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.ConfirmacionCorreoRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;
import pe.edu.cibertec.nutrisalud.service.EvaluacionImcService;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService.Estado;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService.Tipo;

@RestController
@RequestMapping("/api/evaluaciones-imc")
@Tag(name = "Evaluaciones de IMC")
public class EvaluacionImcController {
    private final EvaluacionImcService servicio;
    private final NotificacionEvaluacionService notificaciones;

    public EvaluacionImcController(EvaluacionImcService servicio, NotificacionEvaluacionService notificaciones) {
        this.servicio = servicio;
        this.notificaciones = notificaciones;
    }

    @GetMapping("/recientes")
    public List<EvaluacionImcResponseDTO> listarRecientes() {
        return servicio.listarRecientes();
    }

    @GetMapping("/{id}/notificacion")
    public Estado consultarNotificacion(@PathVariable Long id) {
        return notificaciones.consultar(Tipo.IMC, id);
    }

    @PostMapping("/{id}/notificacion")
    public Estado enviarNotificacion(@PathVariable Long id,
            @Valid @RequestBody ConfirmacionCorreoRequestDTO confirmacion) {
        return notificaciones.enviar(Tipo.IMC, id, confirmacion.destinatario());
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
