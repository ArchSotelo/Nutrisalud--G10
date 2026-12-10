package pe.edu.cibertec.nutrisalud.service;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.cibertec.nutrisalud.dto.EmpresaResponseDTO;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;

@Service
public class EmpresaService {
    private final EmpresaRepository empresas;

    public EmpresaService(EmpresaRepository empresas) {
        this.empresas = empresas;
    }

    @Transactional(readOnly = true)
    public List<EmpresaResponseDTO> listar() {
        return empresas.findAll(Sort.by("razonSocial", "id")).stream()
                .map(empresa -> new EmpresaResponseDTO(empresa.getId(), empresa.getRazonSocial(), empresa.getRuc()))
                .toList();
    }
}
