package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvaluacionImcServiceTest {
    private static final long ID_TRABAJADOR = 7L;
    private static final long ID_MEDICO = 8L;
    private static final LocalDateTime FECHA = LocalDateTime.of(2025, 11, 19, 14, 30);

    @Mock private TrabajadorRepository trabajadores;
    @Mock private UsuarioRepository usuarios;
    @Mock private EvaluacionImcRepository evaluaciones;
    @Mock private Trabajador trabajador;
    @Mock private Usuario medico;
    @Mock private JdbcTemplate jdbc;
    @Mock private ApplicationEventPublisher eventos;
    private EvaluacionImcService servicio;

    @BeforeEach
    void preparar() {
        servicio = new EvaluacionImcService(trabajadores, usuarios, evaluaciones, new EvaluacionImcMapper(), jdbc, eventos);
    }

    @ParameterizedTest
    @CsvSource({
            "73, 1.75, 23.84, NORMAL",
            "73.97, 2, 18.49, BAJO_PESO",
            "73.98, 2, 18.50, NORMAL",
            "100, 2, 25.00, SOBREPESO",
            "120, 2, 30.00, OBESIDAD"
    })
    void calculaClasificaYEnviaElResultadoAPersistencia(
            String peso, String talla, String imc, ClasificacionImc clasificacion) {
        when(trabajadores.buscarConBloqueoDeLectura(ID_TRABAJADOR)).thenReturn(Optional.of(trabajador));
        when(usuarios.findByIdAndRolAndEstadoTrue(ID_MEDICO, "MEDICO")).thenReturn(Optional.of(medico));
        when(trabajador.getId()).thenReturn(ID_TRABAJADOR);
        when(medico.getId()).thenReturn(ID_MEDICO);
        when(evaluaciones.save(any(EvaluacionImc.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        var respuesta = servicio.registrar(ID_MEDICO, solicitud(peso, talla));

        assertEquals(new BigDecimal(imc), respuesta.imc());
        assertEquals(clasificacion, respuesta.clasificacion());
        assertEquals(ID_TRABAJADOR, respuesta.idTrabajador());
        assertEquals(ID_MEDICO, respuesta.idUsuario());
        assertNotNull(respuesta.fechaEvaluacion());
        verify(evaluaciones).save(argThat(evaluacion -> evaluacion.getTrabajador() == trabajador
                && evaluacion.getUsuario() == medico && evaluacion.getImc().equals(new BigDecimal(imc))
                && evaluacion.getClasificacion() == clasificacion));
    }

    @Test
    void rechazaRegistrarSinTrabajador() {
        when(trabajadores.buscarConBloqueoDeLectura(ID_TRABAJADOR)).thenReturn(Optional.empty());

        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio.registrar(ID_MEDICO, solicitud("73", "1.75")));
        verifyNoInteractions(usuarios, evaluaciones);
    }

    @Test
    void rechazaRegistrarSinMedicoActivo() {
        when(trabajadores.buscarConBloqueoDeLectura(ID_TRABAJADOR)).thenReturn(Optional.of(trabajador));
        when(usuarios.findByIdAndRolAndEstadoTrue(ID_MEDICO, "MEDICO")).thenReturn(Optional.empty());

        assertThrows(MedicoNoEncontradoException.class, () -> servicio.registrar(ID_MEDICO, solicitud("73", "1.75")));
        verifyNoInteractions(evaluaciones);
    }

    @Test
    void consultaElResultadoGuardadoEIdentificaAlTrabajador() {
        when(evaluaciones.findById(11L)).thenReturn(Optional.of(
                evaluacion(FECHA, "25.00", ClasificacionImc.SOBREPESO)));
        when(trabajador.getId()).thenReturn(ID_TRABAJADOR);
        when(trabajador.getNombres()).thenReturn("Ana");
        when(trabajador.getApellidos()).thenReturn("Torres");

        var respuesta = servicio.consultar(11L);

        assertEquals(ID_TRABAJADOR, respuesta.idTrabajador());
        assertEquals("Ana", respuesta.trabajador().nombres());
        assertEquals("Torres", respuesta.trabajador().apellidos());
        assertEquals(new BigDecimal("25.00"), respuesta.imc());
        assertEquals(ClasificacionImc.SOBREPESO, respuesta.clasificacion());
    }

    @Test
    void rechazaConsultarUnaEvaluacionInexistente() {
        when(evaluaciones.findById(11L)).thenReturn(Optional.empty());

        assertThrows(EvaluacionImcNoEncontradaException.class, () -> servicio.consultar(11L));
    }

    @Test
    void devuelveHistorialConLasFechasYElOrdenDeLaConsulta() {
        when(trabajadores.existsById(ID_TRABAJADOR)).thenReturn(true);
        when(evaluaciones.findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(ID_TRABAJADOR))
                .thenReturn(List.of(evaluacion(FECHA, "25.00", ClasificacionImc.SOBREPESO),
                        evaluacion(FECHA.minusDays(1), "23.84", ClasificacionImc.NORMAL)));

        var historial = servicio.listarHistorial(ID_TRABAJADOR);

        assertEquals(List.of(FECHA.toInstant(ZoneOffset.UTC), FECHA.minusDays(1).toInstant(ZoneOffset.UTC)),
                historial.stream().map(EvaluacionImcResponseDTO::fechaEvaluacion).toList());
        assertEquals(List.of(new BigDecimal("25.00"), new BigDecimal("23.84")),
                historial.stream().map(EvaluacionImcResponseDTO::imc).toList());
    }

    @Test
    void devuelveHistorialVacioCuandoElTrabajadorNoTieneEvaluaciones() {
        when(trabajadores.existsById(ID_TRABAJADOR)).thenReturn(true);
        when(evaluaciones.findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(ID_TRABAJADOR))
                .thenReturn(List.of());

        assertTrue(servicio.listarHistorial(ID_TRABAJADOR).isEmpty());
    }

    @Test
    void rechazaConsultarHistorialDeTrabajadorInexistente() {
        when(trabajadores.existsById(ID_TRABAJADOR)).thenReturn(false);

        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio.listarHistorial(ID_TRABAJADOR));
        verifyNoInteractions(evaluaciones);
    }

    private EvaluacionImcRequestDTO solicitud(String peso, String talla) {
        return new EvaluacionImcRequestDTO(ID_TRABAJADOR, null,
                new BigDecimal(peso), new BigDecimal(talla), null);
    }

    private EvaluacionImc evaluacion(LocalDateTime fecha, String imc, ClasificacionImc clasificacion) {
        return new EvaluacionImc(trabajador, medico, fecha,
                new BigDecimal("73"), new BigDecimal("1.75"), new BigDecimal(imc), clasificacion, null);
    }
}
