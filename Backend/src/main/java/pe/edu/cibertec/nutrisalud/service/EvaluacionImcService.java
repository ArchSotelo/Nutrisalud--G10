package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.ClasificacionImc;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionImc;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.entity.Usuario;
import pe.edu.cibertec.nutrisalud.exception.EvaluacionImcNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.MedicoNoEncontradoException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.EvaluacionImcMapper;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionImcRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;
import pe.edu.cibertec.nutrisalud.repository.UsuarioRepository;

@Service
public class EvaluacionImcService {
    private final TrabajadorRepository trabajadores;
    private final UsuarioRepository usuarios;
    private final EvaluacionImcRepository evaluaciones;
    private final EvaluacionImcMapper mapper;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher eventos;

    public EvaluacionImcService(TrabajadorRepository trabajadores, UsuarioRepository usuarios,
            EvaluacionImcRepository evaluaciones, EvaluacionImcMapper mapper, JdbcTemplate jdbc,
            ApplicationEventPublisher eventos) {
        this.trabajadores = trabajadores;
        this.usuarios = usuarios;
        this.evaluaciones = evaluaciones;
        this.mapper = mapper;
        this.jdbc = jdbc;
        this.eventos = eventos;
    }

    @Transactional(readOnly = true)
    public List<EvaluacionImcResponseDTO> listarRecientes() {
        return evaluaciones.listarRecientes(PageRequest.of(0, 20)).stream().map(mapper::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public EvaluacionImcResponseDTO consultar(Long id) {
        return evaluaciones.findById(id)
                .map(mapper::aRespuesta)
                .orElseThrow(() -> new EvaluacionImcNoEncontradaException(id));
    }

    @Transactional(readOnly = true)
    public List<EvaluacionImcResponseDTO> listarHistorial(Long idTrabajador) {
        if (!trabajadores.existsById(idTrabajador)) {
            throw new TrabajadorNoEncontradoException(idTrabajador);
        }

        return evaluaciones.findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(idTrabajador)
                .stream()
                .map(mapper::aRespuesta)
                .toList();
    }

    @Transactional
    public EvaluacionImcResponseDTO registrar(Long idMedico, EvaluacionImcRequestDTO solicitud) {
        if (solicitud.idUsuario() != null && !idMedico.equals(solicitud.idUsuario())) {
            throw new AccessDeniedException("El médico de la evaluación debe ser el usuario autenticado");
        }

        Trabajador trabajador = trabajadores.buscarConBloqueoDeLectura(solicitud.idTrabajador())
                .orElseThrow(() -> new TrabajadorNoEncontradoException(solicitud.idTrabajador()));
        Usuario medico = usuarios.findByIdAndRolAndEstadoTrue(idMedico, "MEDICO")
                .orElseThrow(() -> new MedicoNoEncontradoException(idMedico));

        BigDecimal imc = solicitud.pesoKg().divide(solicitud.tallaM().pow(2), 2, RoundingMode.HALF_UP);
        LocalDateTime fechaUtc = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        EvaluacionImc evaluacion = new EvaluacionImc(trabajador, medico, fechaUtc, solicitud.pesoKg(),
                solicitud.tallaM(), imc, ClasificacionImc.segunImc(imc), solicitud.observaciones());

        evaluacion = evaluaciones.save(evaluacion);
        String estado = trabajador.isEnvioAutorizado()
                ? (trabajador.isCorreoVerificado() ? "PENDIENTE" : "POR_VERIFICAR") : "OMITIDO";
        jdbc.update("""
                INSERT INTO notificacion_correo (id_trabajador,tipo_evaluacion,id_imc,destinatario,asunto,estado_envio)
                VALUES (?, 'IMC', ?, ?, 'Resultado de evaluación de IMC', ?)
                """, trabajador.getId(), evaluacion.getId(), trabajador.getCorreo(), estado);
        if (estado.equals("PENDIENTE")) eventos.publishEvent(new ImcRegistrado(evaluacion.getId()));
        return mapper.aRespuesta(evaluacion);
    }
}
