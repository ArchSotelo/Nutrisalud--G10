package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.edu.cibertec.nutrisalud.dto.ConfirmacionCorreoRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService.Estado;
import pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService.Tipo;
import pe.edu.cibertec.nutrisalud.service.SaltoVerticalService;

@RestController
@RequestMapping("/api/evaluaciones-salto-vertical")
@Tag(name = "Evaluaciones de salto vertical")
public class SaltoVerticalController {
    private final SaltoVerticalService servicio;
    private final NotificacionEvaluacionService notificaciones;

    public SaltoVerticalController(SaltoVerticalService servicio, NotificacionEvaluacionService notificaciones) {
        this.servicio = servicio;
        this.notificaciones = notificaciones;
    }

    @GetMapping("/recientes")
    public List<SaltoVerticalResponseDTO> listarRecientes() {
        return servicio.listarRecientes();
    }

    @GetMapping("/{id}")
    public SaltoVerticalResponseDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
    }

    @GetMapping("/trabajador/{idTrabajador}")
    public List<SaltoVerticalResponseDTO> listarHistorial(@PathVariable Long idTrabajador) {
        return servicio.listarHistorial(idTrabajador);
    }

    @GetMapping("/{id}/notificacion")
    public Estado consultarNotificacion(@PathVariable Long id) {
        return notificaciones.consultar(Tipo.SALTO_VERTICAL, id);
    }

    @PostMapping("/{id}/notificacion")
    public Estado enviarNotificacion(@PathVariable Long id,
            @Valid @RequestBody ConfirmacionCorreoRequestDTO confirmacion) {
        return notificaciones.enviar(Tipo.SALTO_VERTICAL, id, confirmacion.destinatario());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaltoVerticalResponseDTO registrar(
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody SaltoVerticalRequestDTO solicitud) {
        return servicio.registrar(usuario.getIdUsuario(), solicitud);
    }
}
