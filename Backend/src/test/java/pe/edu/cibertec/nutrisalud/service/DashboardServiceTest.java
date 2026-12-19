package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO.TipoEvaluacion;
import pe.edu.cibertec.nutrisalud.dto.EvaluacionImcResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.ResultadoEvaluacionDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.ClasificacionImc;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionImc;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.entity.Usuario;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.EvaluacionImcMapper;
import pe.edu.cibertec.nutrisalud.mapper.SaltoVerticalMapper;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionImcRepository;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionSaltoVerticalRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static pe.edu.cibertec.nutrisalud.dto.DashboardEvaluacionesResponseDTO.TipoEvaluacion.*;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {
    private static final long EMPRESA = 7L;
    private static final long PERSONA = 11L;
    private static final LocalDate DIA = LocalDate.of(2026, 12, 31);
    private static final LocalDateTime INICIO_UTC = LocalDateTime.of(2026, 12, 31, 5, 0);
    private static final LocalDateTime FIN_UTC = LocalDateTime.of(2027, 1, 1, 5, 0);

    @Mock private EmpresaRepository empresas;
    @Mock private TrabajadorRepository trabajadores;
    @Mock private EvaluacionImcRepository imc;
    @Mock private EvaluacionSaltoVerticalRepository saltos;
    @Mock private Usuario medico;
    private DashboardService servicio;

    @BeforeEach
    void preparar() {
        servicio = new DashboardService(empresas, trabajadores, imc, saltos,
                new EvaluacionImcMapper(), new SaltoVerticalMapper());
    }

    @Test
    void intercalaElHistorialPorFechaSinMezclarUnidades() {
        when(trabajadores.existsById(PERSONA)).thenReturn(true);
        var mediciones = List.of(medicion(PERSONA, 3, "23.20"), medicion(PERSONA, 1, "24.10"));
        when(imc.filtrarEvaluaciones(null, PERSONA, null, null)).thenReturn(mediciones);
        var pruebas = List.of(salto(PERSONA, 4, 42), salto(PERSONA, 2, 39));
        when(saltos.filtrarEvaluaciones(null, PERSONA, null, null)).thenReturn(pruebas);

        var respuesta = servicio.consultar(null, PERSONA, AMBAS, null, null);

        assertEquals(4, respuesta.totalEvaluaciones());
        assertEquals(1, respuesta.totalTrabajadores());
        assertNull(respuesta.promedioUltimoResultado());
        var filas = respuesta.evaluaciones();
        assertEquals(List.of(9, 8, 7, 6), filas.stream().map(ResultadoEvaluacionDTO::fechaEvaluacion)
                .map(fecha -> fecha.atOffset(java.time.ZoneOffset.UTC).getHour()).toList());
        var ultimoSalto = assertInstanceOf(SaltoVerticalResponseDTO.class, filas.get(0));
        var ultimoImc = assertInstanceOf(EvaluacionImcResponseDTO.class, filas.get(1));
        assertEquals(new BigDecimal("42"), ultimoSalto.alturaSaltoCm());
        assertEquals(new BigDecimal("23.20"), ultimoImc.imc());
        assertEquals(ClasificacionImc.NORMAL, ultimoImc.clasificacion());
    }

    @Test
    void cuentaPersonasDistintasAunqueRepitanTipo() {
        var mediciones = List.of(medicion(PERSONA, 3, "21.00"), medicion(12, 2, "22.00"));
        when(imc.filtrarEvaluaciones(null, null, null, null)).thenReturn(mediciones);
        var pruebas = List.of(salto(PERSONA, 4, 38), salto(13, 1, 40));
        when(saltos.filtrarEvaluaciones(null, null, null, null)).thenReturn(pruebas);

        var respuesta = servicio.consultar(null, null, AMBAS, null, null);

        assertEquals(3, respuesta.totalTrabajadores());
        assertEquals(4, respuesta.totalEvaluaciones());
        assertEquals(List.of(11L, 11L, 12L, 13L), respuesta.evaluaciones().stream()
                .map(ResultadoEvaluacionDTO::idTrabajador).toList());
        assertNull(respuesta.promedioUltimoResultado());
    }

    @ParameterizedTest
    @EnumSource(TipoEvaluacion.class)
    void devuelveListaVaciaSinInventarUnPromedio(TipoEvaluacion tipo) {
        var respuesta = servicio.consultar(null, null, tipo, null, null);

        assertEquals(tipo, respuesta.tipo());
        assertEquals(0, respuesta.totalEvaluaciones());
        assertEquals(0, respuesta.totalTrabajadores());
        assertTrue(respuesta.evaluaciones().isEmpty());
        assertNull(respuesta.promedioUltimoResultado());
    }

    @Test
    void aplicaLosFiltrosATodoElDiaDeLima() {
        when(empresas.existsById(EMPRESA)).thenReturn(true);
        when(trabajadores.existsById(PERSONA)).thenReturn(true);

        var respuesta = servicio.consultar(EMPRESA, PERSONA, AMBAS, DIA, DIA);

        verify(imc).filtrarEvaluaciones(EMPRESA, PERSONA, INICIO_UTC, FIN_UTC);
        verify(saltos).filtrarEvaluaciones(EMPRESA, PERSONA, INICIO_UTC, FIN_UTC);
        assertEquals(EMPRESA, respuesta.idEmpresa());
        assertEquals(PERSONA, respuesta.idTrabajador());
        assertEquals(DIA, respuesta.desde());
        assertEquals(DIA, respuesta.hasta());
        assertEquals(AMBAS, respuesta.tipo());
    }

    @Test
    void filtraImcSoloDesdeLaFechaInicial() {
        servicio.consultar(null, null, IMC, DIA, null);

        verify(imc).filtrarEvaluaciones(null, null, INICIO_UTC, null);
        verifyNoInteractions(saltos, empresas, trabajadores);
    }

    @Test
    void filtraSaltosHastaElFinalDelDia() {
        servicio.consultar(null, null, SALTO_VERTICAL, null, DIA);

        verify(saltos).filtrarEvaluaciones(null, null, null, FIN_UTC);
        verifyNoInteractions(imc, empresas, trabajadores);
    }

    @Test
    void rechazaFechasInvertidasAntesDeConsultar() {
        var error = assertThrows(ResponseStatusException.class,
                () -> servicio.consultar(EMPRESA, PERSONA, AMBAS, DIA.plusDays(1), DIA));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(empresas, trabajadores, imc, saltos);
    }

    @Test
    void rechazaEmpresaInexistente() {
        when(empresas.existsById(EMPRESA)).thenReturn(false);
        assertThrows(EmpresaNoEncontradaException.class,
                () -> servicio.consultar(EMPRESA, PERSONA, IMC, null, null));
        verifyNoInteractions(trabajadores, imc, saltos);
    }

    @Test
    void rechazaTrabajadorInexistente() {
        when(trabajadores.existsById(PERSONA)).thenReturn(false);
        assertThrows(TrabajadorNoEncontradoException.class,
                () -> servicio.consultar(null, PERSONA, SALTO_VERTICAL, null, null));
        verifyNoInteractions(imc, saltos);
    }

    @Test
    void promediaSoloElUltimoImcPorPersonaYRedondea() {
        when(empresas.existsById(EMPRESA)).thenReturn(true);
        var mediciones = List.of(
                medicion(PERSONA, 3, "21.01"), medicion(12, 2, "24.00"), medicion(PERSONA, 1, "23.50"));
        when(imc.filtrarEvaluaciones(EMPRESA, null, null, null)).thenReturn(mediciones);

        var respuesta = servicio.consultar(EMPRESA, null, IMC, null, null);

        assertEquals(3, respuesta.totalEvaluaciones());
        assertEquals(2, respuesta.totalTrabajadores());
        assertEquals(new BigDecimal("22.51"), respuesta.promedioUltimoResultado());
        assertEquals(3, respuesta.evaluaciones().size());
        verifyNoInteractions(saltos);
    }

    @Test
    void promediaAlturasRecientesEnLugarDePotencias() {
        when(empresas.existsById(EMPRESA)).thenReturn(true);
        var pruebas = List.of(salto(12, 3, 35), salto(PERSONA, 2, 46), salto(12, 1, 50));
        when(saltos.filtrarEvaluaciones(EMPRESA, null, null, null)).thenReturn(pruebas);

        var respuesta = servicio.consultar(EMPRESA, null, SALTO_VERTICAL, null, null);

        assertEquals(3, respuesta.totalEvaluaciones());
        assertEquals(2, respuesta.totalTrabajadores());
        assertEquals(new BigDecimal("40.50"), respuesta.promedioUltimoResultado());
        var ultimo = assertInstanceOf(SaltoVerticalResponseDTO.class, respuesta.evaluaciones().getFirst());
        assertEquals("cm", ultimo.unidadAlturaSalto());
        assertEquals("W", ultimo.unidadIndicadorRendimiento());
        assertEquals(new BigDecimal("3240.50"), ultimo.indicadorRendimiento());
        verifyNoInteractions(imc);
    }

    private Trabajador trabajador(long id) {
        var trabajador = mock(Trabajador.class);
        when(trabajador.getId()).thenReturn(id);
        return trabajador;
    }

    private EvaluacionImc medicion(long id, int hora, String valor) {
        var indice = new BigDecimal(valor);
        return new EvaluacionImc(trabajador(id), medico, INICIO_UTC.plusHours(hora),
                indice.multiply(BigDecimal.valueOf(4)), new BigDecimal("2.00"), indice, ClasificacionImc.NORMAL, null);
    }

    private EvaluacionSaltoVertical salto(long id, int hora, int altura) {
        return new EvaluacionSaltoVertical(trabajador(id), medico, INICIO_UTC.plusHours(hora),
                BigDecimal.valueOf(70), BigDecimal.valueOf(200), BigDecimal.valueOf(200 + altura),
                BigDecimal.valueOf(altura), new BigDecimal("3240.50"), null);
    }
}
