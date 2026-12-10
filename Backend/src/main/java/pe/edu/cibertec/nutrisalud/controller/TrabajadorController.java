package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.dto.BusquedaTrabajadoresResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorResponseDTO;
import pe.edu.cibertec.nutrisalud.service.TrabajadorService;

@RestController
@RequestMapping("/api/trabajadores")
@Tag(name = "Trabajadores")
public class TrabajadorController {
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

    @GetMapping("/{id}")
    public TrabajadorResponseDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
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
