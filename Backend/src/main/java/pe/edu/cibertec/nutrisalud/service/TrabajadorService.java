package pe.edu.cibertec.nutrisalud.service;

import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.cibertec.nutrisalud.dto.SugerenciasTrabajadoresResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.Empresa;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.exception.DocumentoDuplicadoException;
import pe.edu.cibertec.nutrisalud.exception.EmpresaConflictoException;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorConReferenciasException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.TrabajadorMapper;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;

@Service
public class TrabajadorService {
    private static final int SUGERENCIAS_POR_PAGINA = 20;
    private final EmpresaRepository empresas;
    private final TrabajadorRepository trabajadores;
    private final TrabajadorMapper mapper;

    public TrabajadorService(EmpresaRepository empresas, TrabajadorRepository trabajadores,
            TrabajadorMapper mapper) {
        this.empresas = empresas;
        this.trabajadores = trabajadores;
        this.mapper = mapper;
    }

    @Transactional
    public TrabajadorResponseDTO registrar(TrabajadorRequestDTO solicitud) {
        Empresa empresa = buscarEmpresaActiva(solicitud.idEmpresa());

        if (trabajadores.existsByTipoDocumentoAndNroDocumento(
                solicitud.tipoDocumento(), solicitud.nroDocumento())) {
            throw new DocumentoDuplicadoException();
        }

        return guardar(mapper.aEntidad(solicitud, empresa), solicitud.idEmpresa());
    }

    @Transactional(readOnly = true)
    public List<TrabajadorResponseDTO> listar() {
        return trabajadores.findAll(Sort.by("id")).stream()
                .map(mapper::aRespuesta)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TrabajadorResponseDTO> buscarPorDocumento(String nroDocumento) {
        return trabajadores.findAllByNroDocumentoOrderByIdAsc(nroDocumento).stream()
                .map(mapper::aRespuesta)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TrabajadorResponseDTO> buscarPorApellido(String apellido) {
        return trabajadores.findAllByApellidosContainingOrderByIdAsc(apellido).stream()
                .map(mapper::aRespuesta)
                .toList();
    }

    @Transactional(readOnly = true)
    public SugerenciasTrabajadoresResponseDTO sugerir(String termino, Long idEmpresa, int pagina) {
        var solicitud = PageRequest.of(pagina - 1, SUGERENCIAS_POR_PAGINA, Sort.by("apellidos", "nombres", "id"));
        boolean parcial = termino.length() >= 3;
        String literal = termino.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        String documento = parcial ? literal + "%" : literal;
        String apellido = parcial ? "%" + literal + "%" : literal;
        var coincidencias = trabajadores.sugerir(documento, apellido, idEmpresa, solicitud);
        var opciones = coincidencias.map(trabajador -> new SugerenciasTrabajadoresResponseDTO.Opcion(
                trabajador.getId(), trabajador.getEmpresa().getId(), trabajador.getNombres(), trabajador.getApellidos(),
                trabajador.getTipoDocumento(), trabajador.getNroDocumento(), trabajador.getEmpresa().getRazonSocial()));
        return new SugerenciasTrabajadoresResponseDTO(
                opciones.getContent(), pagina, opciones.getTotalPages(), opciones.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TrabajadorResponseDTO consultar(Long id) {
        return trabajadores.findById(id)
                .map(mapper::aRespuesta)
                .orElseThrow(() -> new TrabajadorNoEncontradoException(id));
    }

    @Transactional
    public TrabajadorResponseDTO actualizar(Long id, TrabajadorRequestDTO solicitud) {
        Trabajador trabajador = trabajadores.buscarConBloqueoDeEscritura(id)
                .orElseThrow(() -> new TrabajadorNoEncontradoException(id));
        Empresa empresaActual = trabajador.getEmpresa();
        Empresa empresa = solicitud.idEmpresa().equals(empresaActual.getId())
                ? empresaActual : buscarEmpresaActiva(solicitud.idEmpresa());

        if (trabajadores.existsByTipoDocumentoAndNroDocumentoAndIdNot(
                solicitud.tipoDocumento(), solicitud.nroDocumento(), id)) {
            throw new DocumentoDuplicadoException();
        }

        mapper.actualizar(trabajador, solicitud, empresa);
        return guardar(trabajador, solicitud.idEmpresa());
    }

    @Transactional
    public TrabajadorResponseDTO verificarCorreo(Long id, String correo) {
        Trabajador trabajador = trabajadorConCorreoActual(id, correo);
        trabajador.verificarCorreo();
        return mapper.aRespuesta(trabajador);
    }

    @Transactional
    public TrabajadorResponseDTO actualizarAutorizacionCorreo(Long id, String correo, boolean autorizado) {
        Trabajador trabajador = trabajadorConCorreoActual(id, correo);
        if (autorizado && !trabajador.isCorreoVerificado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Verifica el correo antes de registrar la autorización");
        }
        trabajador.establecerEnvioAutorizado(autorizado);
        return mapper.aRespuesta(trabajador);
    }

    private Trabajador trabajadorConCorreoActual(Long id, String correo) {
        Trabajador trabajador = trabajadores.buscarConBloqueoDeEscritura(id)
                .orElseThrow(() -> new TrabajadorNoEncontradoException(id));
        if (!trabajador.getCorreo().equals(correo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo del trabajador cambió. Actualiza la ficha antes de continuar");
        }
        return trabajador;
    }

    @Transactional
    public void eliminar(Long id) {
        try {
            if (trabajadores.eliminarPorId(id) == 0) {
                throw new TrabajadorNoEncontradoException(id);
            }
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion
                    && restriccion.getErrorCode() == 1451) {
                throw new TrabajadorConReferenciasException(id);
            }
            throw excepcion;
        }
    }

    private Empresa buscarEmpresaActiva(Long idEmpresa) {
        Empresa empresa = empresas.buscarParaAsignarTrabajador(idEmpresa)
                .orElseThrow(() -> new EmpresaNoEncontradaException(idEmpresa));
        if (!empresa.isEstado()) {
            throw new EmpresaConflictoException("Selecciona una empresa activa para asignar al trabajador.");
        }
        return empresa;
    }

    private TrabajadorResponseDTO guardar(Trabajador trabajador, Long idEmpresa) {
        try {
            return mapper.aRespuesta(trabajadores.saveAndFlush(trabajador));
        } catch (DataIntegrityViolationException excepcion) {
            if (excepcion.getCause() instanceof ConstraintViolationException restriccion) {
                String nombre = restriccion.getConstraintName();
                if (restriccion.getErrorCode() == 1062 && coincide(nombre, "uq_trabajador_documento")) {
                    throw new DocumentoDuplicadoException();
                }
                // La empresa es la única clave foránea de trabajador en el esquema V4.
                if (restriccion.getErrorCode() == 1452) {
                    throw new EmpresaNoEncontradaException(idEmpresa);
                }
            }
            throw excepcion;
        }
    }

    private boolean coincide(String nombre, String restriccion) {
        return nombre != null && (nombre.equals(restriccion) || nombre.endsWith("." + restriccion));
    }
}
