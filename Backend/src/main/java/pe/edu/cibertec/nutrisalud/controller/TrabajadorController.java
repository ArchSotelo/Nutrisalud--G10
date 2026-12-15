package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.dto.BusquedaTrabajadoresResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.SugerenciasTrabajadoresResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorResponseDTO;
import pe.edu.cibertec.nutrisalud.service.TrabajadorService;

@RestController
@RequestMapping("/api/trabajadores")
@Tag(name = "Trabajadores")
public class TrabajadorController {
    public record VerificacionCorreo(@NotBlank @Email @Size(max = 254) String correo) {}
    public record AutorizacionCorreo(@NotBlank @Email @Size(max = 254) String correo, @NotNull Boolean autorizado) {}
    private final TrabajadorService servicio;

    public TrabajadorController(TrabajadorService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<TrabajadorResponseDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar trabajadores por documento o apellido",
            description = "Envía solo nroDocumento para una búsqueda exacta o apellido para una coincidencia parcial.")
    public BusquedaTrabajadoresResponseDTO buscar(
            @RequestParam(required = false) @Pattern(regexp = "(?=.*[!-~])[ -~]{1,20}") String nroDocumento,
            @RequestParam(required = false) @Size(max = 100) String apellido) {
        if ((nroDocumento == null && apellido == null) || (nroDocumento != null && apellido != null)
                || (apellido != null && apellido.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa un documento o un apellido");
        }
        List<TrabajadorResponseDTO> trabajadores = nroDocumento != null
                ? servicio.buscarPorDocumento(nroDocumento) : servicio.buscarPorApellido(apellido.strip());
        String criterio = nroDocumento != null ? "documento" : "apellido";
        String mensaje = trabajadores.isEmpty() ? "No se encontraron trabajadores con ese " + criterio : null;
        return new BusquedaTrabajadoresResponseDTO(trabajadores, mensaje);
    }

    @GetMapping("/sugerencias")
    @Operation(summary = "Sugerir trabajadores por inicio del documento o parte del apellido",
            description = "Admite un filtro opcional por empresa. Con uno o dos caracteres se buscan coincidencias exactas. Se devuelven 20 resultados por página.")
    public SugerenciasTrabajadoresResponseDTO sugerir(
            @RequestParam @Size(max = 100) String termino,
            @RequestParam(required = false) @Positive Long idEmpresa,
            @RequestParam(defaultValue = "1") @Min(1) int pagina) {
        String busqueda = termino.strip();
        if (busqueda.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa un documento o un apellido");
        }
        return servicio.sugerir(busqueda, idEmpresa, pagina);
    }

    @GetMapping("/{id}")
    public TrabajadorResponseDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
    }

    @PostMapping("/{id}/correo/verificacion")
    public TrabajadorResponseDTO verificarCorreo(@PathVariable Long id, @Valid @RequestBody VerificacionCorreo solicitud) {
        return servicio.verificarCorreo(id, solicitud.correo());
    }

    @PutMapping("/{id}/correo/autorizacion")
    public TrabajadorResponseDTO actualizarAutorizacion(@PathVariable Long id, @Valid @RequestBody AutorizacionCorreo solicitud) {
        return servicio.actualizarAutorizacionCorreo(id, solicitud.correo(), solicitud.autorizado());
    }

    @PutMapping("/{id}")
    public TrabajadorResponseDTO actualizar(@PathVariable Long id,
            @Valid @RequestBody TrabajadorRequestDTO solicitud) {
        return servicio.actualizar(id, solicitud);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        servicio.eliminar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrabajadorResponseDTO registrar(@Valid @RequestBody TrabajadorRequestDTO solicitud) {
        return servicio.registrar(solicitud);
    }
}
