package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.entity.Usuario;
import pe.edu.cibertec.nutrisalud.exception.MedicoNoEncontradoException;
import pe.edu.cibertec.nutrisalud.exception.SaltoVerticalInvalidoException;
import pe.edu.cibertec.nutrisalud.exception.SaltoVerticalNoEncontradoException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.SaltoVerticalMapper;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionSaltoVerticalRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;
import pe.edu.cibertec.nutrisalud.repository.UsuarioRepository;

@Service
public class SaltoVerticalService {
    private static final BigDecimal ALTURA_MAXIMA_CM = new BigDecimal("150");
    private static final BigDecimal COEFICIENTE_ALTURA = new BigDecimal("60.7");
    private static final BigDecimal COEFICIENTE_MASA = new BigDecimal("45.3");
    private static final BigDecimal CONSTANTE_SAYERS = new BigDecimal("2055");

    private final TrabajadorRepository trabajadores;
    private final UsuarioRepository usuarios;
    private final EvaluacionSaltoVerticalRepository evaluaciones;
    private final SaltoVerticalMapper mapper;

    public SaltoVerticalService(TrabajadorRepository trabajadores, UsuarioRepository usuarios,
            EvaluacionSaltoVerticalRepository evaluaciones, SaltoVerticalMapper mapper) {
        this.trabajadores = trabajadores;
        this.usuarios = usuarios;
        this.evaluaciones = evaluaciones;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<SaltoVerticalResponseDTO> listarRecientes() {
        return evaluaciones.listarRecientes(PageRequest.of(0, 20)).stream().map(mapper::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public SaltoVerticalResponseDTO consultar(Long id) {
        return evaluaciones.findById(id)
                .map(mapper::aRespuesta)
                .orElseThrow(() -> new SaltoVerticalNoEncontradoException(id));
    }

    @Transactional(readOnly = true)
    public List<SaltoVerticalResponseDTO> listarHistorial(Long idTrabajador) {
        if (!trabajadores.existsById(idTrabajador)) {
            throw new TrabajadorNoEncontradoException(idTrabajador);
        }

        return evaluaciones.findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(idTrabajador)
                .stream()
                .map(mapper::aRespuesta)
                .toList();
    }

    @Transactional
    public SaltoVerticalResponseDTO registrar(Long idMedico, SaltoVerticalRequestDTO solicitud) {
        if (solicitud.idUsuario() != null && !idMedico.equals(solicitud.idUsuario())) {
            throw new AccessDeniedException("El médico de la evaluación debe ser el usuario autenticado");
        }

        BigDecimal altura = solicitud.alcanceSaltoCm().subtract(solicitud.alcancePieCm());
        if (altura.signum() <= 0 || altura.compareTo(ALTURA_MAXIMA_CM) > 0) {
            throw new SaltoVerticalInvalidoException(
                    "El alcance del salto debe superar el alcance de pie por un máximo de 150 cm");
        }

        BigDecimal indicador = COEFICIENTE_ALTURA.multiply(altura)
                .add(COEFICIENTE_MASA.multiply(solicitud.masaKg()))
                .subtract(CONSTANTE_SAYERS)
                .setScale(2, RoundingMode.HALF_UP);
        if (indicador.signum() <= 0) {
            throw new SaltoVerticalInvalidoException("Las medidas deben producir un indicador de rendimiento positivo");
        }

        Trabajador trabajador = trabajadores.buscarConBloqueoDeLectura(solicitud.idTrabajador())
                .orElseThrow(() -> new TrabajadorNoEncontradoException(solicitud.idTrabajador()));
        Usuario medico = usuarios.findByIdAndRolAndEstadoTrue(idMedico, "MEDICO")
                .orElseThrow(() -> new MedicoNoEncontradoException(idMedico));

        LocalDateTime fechaUtc = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        EvaluacionSaltoVertical evaluacion = new EvaluacionSaltoVertical(trabajador, medico, fechaUtc,
                solicitud.masaKg(), solicitud.alcancePieCm(), solicitud.alcanceSaltoCm(), altura, indicador,
                solicitud.observaciones());

        return mapper.aRespuesta(evaluaciones.save(evaluacion));
    }
}
