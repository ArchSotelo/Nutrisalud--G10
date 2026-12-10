package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO.TipoEvaluacion;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.mapper.EvaluacionImcMapper;
import pe.edu.cibertec.nutrisalud.mapper.SaltoVerticalMapper;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionImcRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionSaltoVerticalRepository;

@Service
public class DashboardService {
    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    private final EmpresaRepository empresas;
    private final EvaluacionImcRepository imc;
    private final EvaluacionSaltoVerticalRepository saltos;
    private final EvaluacionImcMapper imcMapper;
    private final SaltoVerticalMapper saltoMapper;

    public DashboardService(EmpresaRepository empresas, EvaluacionImcRepository imc,
            EvaluacionSaltoVerticalRepository saltos, EvaluacionImcMapper imcMapper, SaltoVerticalMapper saltoMapper) {
        this.empresas = empresas;
        this.imc = imc;
        this.saltos = saltos;
        this.imcMapper = imcMapper;
        this.saltoMapper = saltoMapper;
    }

    @Transactional(readOnly = true)
    public DashboardEvaluacionesResponseDTO<?> consultar(
            Long idEmpresa, TipoEvaluacion tipo, LocalDate desde, LocalDate hasta) {
        if (desde.isAfter(hasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha inicial debe ser anterior o igual a la fecha final");
        }
        if (!empresas.existsById(idEmpresa)) {
            throw new EmpresaNoEncontradaException(idEmpresa);
        }

        LocalDateTime inicio = inicioUtc(desde);
        LocalDateTime finExclusivo = inicioUtc(hasta.plusDays(1));

        return switch (tipo) {
            case IMC -> {
                List<EvaluacionImcResponseDTO> evaluaciones = imc.buscarPorEmpresaYPeriodo(idEmpresa, inicio, finExclusivo)
                        .stream().map(imcMapper::aRespuesta).toList();
                yield resumir(idEmpresa, tipo, desde, hasta, evaluaciones,
                        EvaluacionImcResponseDTO::idTrabajador, EvaluacionImcResponseDTO::imc);
            }
            case SALTO_VERTICAL -> {
                List<SaltoVerticalResponseDTO> evaluaciones = saltos.buscarPorEmpresaYPeriodo(idEmpresa, inicio, finExclusivo)
                        .stream().map(saltoMapper::aRespuesta).toList();
                yield resumir(idEmpresa, tipo, desde, hasta, evaluaciones,
                        SaltoVerticalResponseDTO::idTrabajador, SaltoVerticalResponseDTO::alturaSaltoCm);
            }
        };
    }

    private LocalDateTime inicioUtc(LocalDate fecha) {
        return LocalDateTime.ofInstant(fecha.atStartOfDay(ZONA_LIMA).toInstant(), ZoneOffset.UTC);
    }

    private <T> DashboardEvaluacionesResponseDTO<T> resumir(Long idEmpresa, TipoEvaluacion tipo,
            LocalDate desde, LocalDate hasta, List<T> evaluaciones,
            Function<T, Long> idTrabajador, Function<T, BigDecimal> resultado) {
        Map<Long, BigDecimal> ultimos = new HashMap<>();
        // Las consultas entregan primero la evaluación más reciente.
        for (T evaluacion : evaluaciones) {
            ultimos.putIfAbsent(idTrabajador.apply(evaluacion), resultado.apply(evaluacion));
        }

        BigDecimal promedio = ultimos.isEmpty() ? null : ultimos.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(ultimos.size()), 2, RoundingMode.HALF_UP);
        return new DashboardEvaluacionesResponseDTO<>(idEmpresa, tipo, desde, hasta,
                evaluaciones.size(), ultimos.size(), promedio, evaluaciones);
    }
}
