package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO.TipoEvaluacion;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.ResultadoEvaluacionDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.EvaluacionImcMapper;
import pe.edu.cibertec.nutrisalud.mapper.SaltoVerticalMapper;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionImcRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionSaltoVerticalRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;

@Service
public class DashboardService {
    private static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    private final EmpresaRepository empresas;
    private final TrabajadorRepository trabajadores;
    private final EvaluacionImcRepository imc;
    private final EvaluacionSaltoVerticalRepository saltos;
    private final EvaluacionImcMapper imcMapper;
    private final SaltoVerticalMapper saltoMapper;

    public DashboardService(EmpresaRepository empresas, TrabajadorRepository trabajadores, EvaluacionImcRepository imc,
            EvaluacionSaltoVerticalRepository saltos, EvaluacionImcMapper imcMapper, SaltoVerticalMapper saltoMapper) {
        this.empresas = empresas;
        this.trabajadores = trabajadores;
        this.imc = imc;
        this.saltos = saltos;
        this.imcMapper = imcMapper;
        this.saltoMapper = saltoMapper;
    }

    @Transactional(readOnly = true)
    public DashboardEvaluacionesResponseDTO<?> consultar(
            Long idEmpresa, Long idTrabajador, TipoEvaluacion tipo, LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha inicial debe ser anterior o igual a la fecha final");
        }
        if (idEmpresa != null && !empresas.existsById(idEmpresa)) {
            throw new EmpresaNoEncontradaException(idEmpresa);
        }
        if (idTrabajador != null && !trabajadores.existsById(idTrabajador)) {
            throw new TrabajadorNoEncontradoException(idTrabajador);
        }

        LocalDateTime inicio = desde == null ? null : inicioUtc(desde);
        LocalDateTime finExclusivo = hasta == null ? null : inicioUtc(hasta.plusDays(1));

        List<EvaluacionImcResponseDTO> resultadosImc = tipo == TipoEvaluacion.SALTO_VERTICAL ? List.of()
                : imc.filtrarEvaluaciones(idEmpresa, idTrabajador, inicio, finExclusivo)
                        .stream().map(imcMapper::aRespuesta).toList();
        List<SaltoVerticalResponseDTO> resultadosSalto = tipo == TipoEvaluacion.IMC ? List.of()
                : saltos.filtrarEvaluaciones(idEmpresa, idTrabajador, inicio, finExclusivo)
                        .stream().map(saltoMapper::aRespuesta).toList();
        return switch (tipo) {
            case IMC -> resumir(idEmpresa, idTrabajador, tipo, desde, hasta, resultadosImc, EvaluacionImcResponseDTO::imc);
            case SALTO_VERTICAL -> resumir(idEmpresa, idTrabajador, tipo, desde, hasta, resultadosSalto, SaltoVerticalResponseDTO::alturaSaltoCm);
            case AMBAS -> {
                List<ResultadoEvaluacionDTO> evaluaciones = Stream.<ResultadoEvaluacionDTO>concat(
                                resultadosImc.stream(), resultadosSalto.stream())
                        .sorted(Comparator.comparing(ResultadoEvaluacionDTO::fechaEvaluacion).reversed()).toList();
                int totalTrabajadores = (int) evaluaciones.stream().map(ResultadoEvaluacionDTO::idTrabajador).distinct().count();
                yield new DashboardEvaluacionesResponseDTO<>(idEmpresa, idTrabajador, tipo, desde, hasta,
                        evaluaciones.size(), totalTrabajadores, null, evaluaciones);
            }
        };
    }

    private LocalDateTime inicioUtc(LocalDate fecha) {
        return LocalDateTime.ofInstant(fecha.atStartOfDay(ZONA_LIMA).toInstant(), ZoneOffset.UTC);
    }

    private <T extends ResultadoEvaluacionDTO> DashboardEvaluacionesResponseDTO<T> resumir(
            Long idEmpresa, Long idTrabajador, TipoEvaluacion tipo, LocalDate desde, LocalDate hasta,
            List<T> evaluaciones, Function<T, BigDecimal> resultado) {
        Map<Long, BigDecimal> ultimos = new HashMap<>();
        // Las consultas entregan primero la evaluación más reciente.
        for (T evaluacion : evaluaciones) {
            ultimos.putIfAbsent(evaluacion.idTrabajador(), resultado.apply(evaluacion));
        }

        BigDecimal promedio = ultimos.isEmpty() ? null : ultimos.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(ultimos.size()), 2, RoundingMode.HALF_UP);
        return new DashboardEvaluacionesResponseDTO<>(idEmpresa, idTrabajador, tipo, desde, hasta,
                evaluaciones.size(), ultimos.size(), promedio, evaluaciones);
    }
}
