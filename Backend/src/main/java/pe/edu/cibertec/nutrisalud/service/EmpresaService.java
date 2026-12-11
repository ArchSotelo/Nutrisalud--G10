package pe.edu.cibertec.nutrisalud.service;

import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.cibertec.nutrisalud.dto.EmpresaResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.EmpresaDetalleResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.EmpresaRequestDTO;
import pe.edu.cibertec.nutrisalud.entity.Empresa;
import pe.edu.cibertec.nutrisalud.exception.EmpresaConflictoException;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;

@Service
public class EmpresaService {
    private static final Sort ORDEN = Sort.by("razonSocial", "id");
    private final EmpresaRepository empresas;

    public EmpresaService(EmpresaRepository empresas) {
        this.empresas = empresas;
    }

    @Transactional(readOnly = true)
    public List<EmpresaResponseDTO> listar() {
        return empresas.findAll(ORDEN).stream()
                .map(empresa -> new EmpresaResponseDTO(empresa.getId(), empresa.getRazonSocial(),
                        empresa.getRuc(), empresa.isEstado()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmpresaDetalleResponseDTO> listarGestion() {
        return empresas.findAll(ORDEN).stream().map(EmpresaDetalleResponseDTO::de).toList();
    }

    @Transactional(readOnly = true)
    public EmpresaDetalleResponseDTO consultar(Long id) {
        return EmpresaDetalleResponseDTO.de(buscar(id));
    }

    @Transactional
    public EmpresaDetalleResponseDTO crear(EmpresaRequestDTO solicitud) {
        Empresa empresa = new Empresa(solicitud.razonSocial().strip(), solicitud.ruc(), opcional(solicitud.sector()),
                opcional(solicitud.direccion()), opcional(solicitud.telefono()), solicitud.estado());
        return guardar(empresa);
    }

    @Transactional
    public EmpresaDetalleResponseDTO editar(Long id, EmpresaRequestDTO solicitud) {
        Empresa empresa = buscar(id);
        empresa.actualizar(solicitud.razonSocial().strip(), solicitud.ruc(), opcional(solicitud.sector()),
                opcional(solicitud.direccion()), opcional(solicitud.telefono()), solicitud.estado());
        return guardar(empresa);
    }

    @Transactional
    public void eliminar(Long id) {
        Empresa empresa = buscar(id);
        try {
            empresas.delete(empresa);
            empresas.flush();
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion
                    && restriccion.getErrorCode() == 1451) {
                throw new EmpresaConflictoException("La empresa tiene trabajadores asociados. Puedes desactivarla desde Editar.");
            }
            throw excepcion;
        }
    }

    private Empresa buscar(Long id) {
        return empresas.findById(id).orElseThrow(() -> new EmpresaNoEncontradaException(id));
    }

    private EmpresaDetalleResponseDTO guardar(Empresa empresa) {
        try {
            return EmpresaDetalleResponseDTO.de(empresas.saveAndFlush(empresa));
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion
                    && restriccion.getErrorCode() == 1062) {
                throw new EmpresaConflictoException("El RUC ya está registrado.");
            }
            throw excepcion;
        }
    }

    private String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
