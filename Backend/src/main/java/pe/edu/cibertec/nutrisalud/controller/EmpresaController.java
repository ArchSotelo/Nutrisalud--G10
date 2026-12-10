package pe.edu.cibertec.nutrisalud.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.cibertec.nutrisalud.dto.EmpresaResponseDTO;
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
}
