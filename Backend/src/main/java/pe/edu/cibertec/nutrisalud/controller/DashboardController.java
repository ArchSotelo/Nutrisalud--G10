package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO.TipoEvaluacion;
import pe.edu.cibertec.nutrisalud.service.DashboardService;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {
    private final DashboardService servicio;

    public DashboardController(DashboardService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/evaluaciones")
    @Operation(summary = "Filtrar evaluaciones por empresa, trabajador, fechas y tipo",
            description = "Las fechas desde y hasta se incluyen en la consulta y se interpretan en la zona horaria de Lima.")
    public DashboardEvaluacionesResponseDTO<?> consultar(
            @RequestParam(required = false) @Positive Long idEmpresa,
            @RequestParam(required = false) @Positive Long idTrabajador,
            @RequestParam(defaultValue = "AMBAS") TipoEvaluacion tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate hasta) {
        return servicio.consultar(idEmpresa, idTrabajador, tipo, desde, hasta);
    }
}
