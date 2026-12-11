package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.cibertec.nutrisalud.dto.EmpresaResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.EmpresaDetalleResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.EmpresaRequestDTO;
import pe.edu.cibertec.nutrisalud.service.EmpresaService;

@RestController
@RequestMapping("/api/empresas")
@Tag(name = "Empresas")
public class EmpresaController {
    private final EmpresaService servicio;

    public EmpresaController(EmpresaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<EmpresaResponseDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/gestion")
    public List<EmpresaDetalleResponseDTO> listarGestion() {
        return servicio.listarGestion();
    }

    @GetMapping("/{id}")
    public EmpresaDetalleResponseDTO consultar(@PathVariable @Positive Long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpresaDetalleResponseDTO crear(@Valid @RequestBody EmpresaRequestDTO solicitud) {
        return servicio.crear(solicitud);
    }

    @PutMapping("/{id}")
    public EmpresaDetalleResponseDTO editar(@PathVariable @Positive Long id, @Valid @RequestBody EmpresaRequestDTO solicitud) {
        return servicio.editar(id, solicitud);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable @Positive Long id) {
        servicio.eliminar(id);
    }
}
