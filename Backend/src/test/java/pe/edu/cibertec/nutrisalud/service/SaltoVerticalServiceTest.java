package pe.edu.cibertec.nutrisalud.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalRequestDTO;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.entity.Usuario;
import pe.edu.cibertec.nutrisalud.exception.SaltoVerticalInvalidoException;
import pe.edu.cibertec.nutrisalud.exception.SaltoVerticalNoEncontradoException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.SaltoVerticalMapper;
import pe.edu.cibertec.nutrisalud.repository.EvaluacionSaltoVerticalRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;
import pe.edu.cibertec.nutrisalud.repository.UsuarioRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SaltoVerticalServiceTest {
    @Mock private TrabajadorRepository trabajadores;
    @Mock private UsuarioRepository usuarios;
    @Mock private EvaluacionSaltoVerticalRepository evaluaciones;

    @Test
    void calculaConDecimalesYGuardaParaElTrabajadorYMedicoIndicados() {
        Trabajador trabajador = mock(Trabajador.class);
        Usuario medico = mock(Usuario.class);
        when(trabajador.getId()).thenReturn(1L);
        when(trabajador.getNombres()).thenReturn("Ana");
        when(trabajador.getApellidos()).thenReturn("Torres");
        when(medico.getId()).thenReturn(2L);
        when(trabajadores.buscarConBloqueoDeLectura(1L)).thenReturn(Optional.of(trabajador));
        when(usuarios.findByIdAndRolAndEstadoTrue(2L, "MEDICO")).thenReturn(Optional.of(medico));
        when(evaluaciones.save(any(EvaluacionSaltoVertical.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        var respuesta = servicio().registrar(2L, solicitud("70", "200.00", "240.01"));

        assertEquals(1L, respuesta.idTrabajador());
        assertEquals(2L, respuesta.idUsuario());
        assertEquals("Ana", respuesta.trabajador().nombres());
        assertEquals("Torres", respuesta.trabajador().apellidos());
        assertEquals(new BigDecimal("40.01"), respuesta.alturaSaltoCm());
        assertEquals(new BigDecimal("3544.61"), respuesta.indicadorRendimiento());
        assertNotNull(respuesta.fechaEvaluacion());
        verify(evaluaciones).save(argThat(evaluacion -> evaluacion.getTrabajador() == trabajador
                && evaluacion.getUsuario() == medico));
    }

    @ParameterizedTest
    @CsvSource({"70, 200, 200", "70, 200, 199", "70, 199.99, 350", "30, 200, 201"})
    void rechazaCombinacionesInvalidasSinGuardar(String masa, String pie, String salto) {
        assertThrows(SaltoVerticalInvalidoException.class,
                () -> servicio().registrar(2L, solicitud(masa, pie, salto)));
        verifyNoInteractions(trabajadores, usuarios, evaluaciones);
    }

    @Test
    void rechazaConsultarUnaEvaluacionInexistente() {
        when(evaluaciones.findById(10L)).thenReturn(Optional.empty());

        assertThrows(SaltoVerticalNoEncontradoException.class, () -> servicio().consultar(10L));
        verifyNoInteractions(trabajadores, usuarios);
    }

    @Test
    void devuelveHistorialVacioParaTrabajadorSinSaltos() {
        when(trabajadores.existsById(1L)).thenReturn(true);
        when(evaluaciones.findAllByTrabajador_IdOrderByFechaEvaluacionDescIdDesc(1L)).thenReturn(List.of());

        assertTrue(servicio().listarHistorial(1L).isEmpty());
    }

    @Test
    void rechazaConsultarHistorialDeTrabajadorInexistente() {
        when(trabajadores.existsById(1L)).thenReturn(false);

        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio().listarHistorial(1L));
        verifyNoInteractions(evaluaciones);
    }

    private SaltoVerticalService servicio() {
        return new SaltoVerticalService(trabajadores, usuarios, evaluaciones, new SaltoVerticalMapper());
    }

    private SaltoVerticalRequestDTO solicitud(String masa, String pie, String salto) {
        return new SaltoVerticalRequestDTO(1L, 2L, new BigDecimal(masa),
                new BigDecimal(pie), new BigDecimal(salto), null);
    }
}
