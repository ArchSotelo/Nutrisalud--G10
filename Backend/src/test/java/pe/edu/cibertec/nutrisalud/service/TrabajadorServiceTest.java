package pe.edu.cibertec.nutrisalud.service;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.cibertec.nutrisalud.controller.TrabajadorController;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorRequestDTO;
import pe.edu.cibertec.nutrisalud.dto.TrabajadorResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.Empresa;
import pe.edu.cibertec.nutrisalud.entity.TipoDocumento;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.exception.DocumentoDuplicadoException;
import pe.edu.cibertec.nutrisalud.exception.EmpresaConflictoException;
import pe.edu.cibertec.nutrisalud.exception.EmpresaNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorConReferenciasException;
import pe.edu.cibertec.nutrisalud.exception.TrabajadorNoEncontradoException;
import pe.edu.cibertec.nutrisalud.mapper.TrabajadorMapper;
import pe.edu.cibertec.nutrisalud.repository.EmpresaRepository;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrabajadorServiceTest {
    private final TrabajadorRequestDTO solicitud = new TrabajadorRequestDTO(
            7L, TipoDocumento.DNI, "01234567", "Ana", "Torres", "ana@example.test",
            null, null, null);

    @Mock private EmpresaRepository empresas;
    @Mock private TrabajadorRepository trabajadores;
    @Mock private Empresa empresa;
    private TrabajadorService servicio;

    @BeforeEach
    void preparar() {
        servicio = new TrabajadorService(empresas, trabajadores, new TrabajadorMapper());
    }

    @Test
    void registraYRetiraAutorizacionTrasVerificarCorreo() {
        Trabajador trabajador = new Trabajador(empresa, TipoDocumento.DNI, "01234567", "Ana", "Torres", "ana@example.test", null, null, null);
        when(trabajadores.buscarConBloqueoDeEscritura(1L)).thenReturn(Optional.of(trabajador));
        when(empresa.getId()).thenReturn(7L);
        assertThrows(ResponseStatusException.class, () -> servicio.actualizarAutorizacionCorreo(1L, "ana@example.test", true));
        assertTrue(servicio.verificarCorreo(1L, "ana@example.test").correoVerificado());
        assertTrue(servicio.actualizarAutorizacionCorreo(1L, "ana@example.test", true).envioAutorizado());
        assertFalse(servicio.actualizarAutorizacionCorreo(1L, "ana@example.test", false).envioAutorizado());
        trabajador.actualizarDatos(empresa, TipoDocumento.DNI, "01234567", "Ana", "Torres", "nuevo@example.test", null, null, null);
        assertFalse(trabajador.isCorreoVerificado());
        assertFalse(trabajador.isEnvioAutorizado());
        assertThrows(ResponseStatusException.class, () -> servicio.verificarCorreo(1L, "ana@example.test"));
    }

    @Test
    void guardaYDevuelveLosDatosConLosValoresIniciales() {
        when(empresas.buscarParaAsignarTrabajador(7L)).thenReturn(Optional.of(empresa));
        when(empresa.isEstado()).thenReturn(true);
        when(empresa.getId()).thenReturn(7L);
        when(trabajadores.saveAndFlush(any(Trabajador.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        TrabajadorResponseDTO respuesta = servicio.registrar(solicitud);

        assertEquals(7L, respuesta.idEmpresa());
        assertEquals("01234567", respuesta.nroDocumento());
        assertEquals("ana@example.test", respuesta.correo());
        assertTrue(respuesta.estado());
        assertFalse(respuesta.correoVerificado());
        assertFalse(respuesta.envioAutorizado());
        verify(trabajadores).saveAndFlush(any(Trabajador.class));
    }

    @Test
    void rechazaEmpresaInexistente() {
        when(empresas.buscarParaAsignarTrabajador(7L)).thenReturn(Optional.empty());

        assertThrows(EmpresaNoEncontradaException.class, () -> servicio.registrar(solicitud));
        verifyNoInteractions(trabajadores);
    }

    @Test
    void traduceLaClaveForaneaSiLaEmpresaDesapareceAntesDelGuardado() {
        when(empresas.buscarParaAsignarTrabajador(7L)).thenReturn(Optional.of(empresa));
        when(empresa.isEstado()).thenReturn(true);
        var errorSql = new SQLException("Violación de clave foránea", "23000", 1452);
        var restriccion = new ConstraintViolationException("Inserción rechazada", errorSql, null);
        when(trabajadores.saveAndFlush(any(Trabajador.class)))
                .thenThrow(new DataIntegrityViolationException("Inserción rechazada", restriccion));

        assertThrows(EmpresaNoEncontradaException.class, () -> servicio.registrar(solicitud));
    }

    @Test
    void rechazaDocumentoDuplicadoSinGuardar() {
        when(empresas.buscarParaAsignarTrabajador(7L)).thenReturn(Optional.of(empresa));
        when(empresa.isEstado()).thenReturn(true);
        when(trabajadores.existsByTipoDocumentoAndNroDocumento(TipoDocumento.DNI, "01234567"))
                .thenReturn(true);

        assertThrows(DocumentoDuplicadoException.class, () -> servicio.registrar(solicitud));
        verify(trabajadores, never()).saveAndFlush(any());
    }

    @Test
    void rechazaEmpresaInactivaAlRegistrar() {
        when(empresas.buscarParaAsignarTrabajador(7L)).thenReturn(Optional.of(empresa));
        when(empresa.isEstado()).thenReturn(false);

        assertThrows(EmpresaConflictoException.class, () -> servicio.registrar(solicitud));
        verifyNoInteractions(trabajadores);
    }

    @Test
    void listaLosTrabajadoresOrdenadosPorId() {
        Trabajador trabajador = trabajadorRegistrado();
        when(trabajadores.findAll(Sort.by("id"))).thenReturn(List.of(trabajador));

        assertEquals(List.of("01234567"), servicio.listar().stream()
                .map(TrabajadorResponseDTO::nroDocumento).toList());
    }

    @Test
    void consultaUnTrabajadorPorId() {
        when(trabajadores.findById(9L)).thenReturn(Optional.of(trabajadorRegistrado()));

        assertEquals("01234567", servicio.consultar(9L).nroDocumento());
        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio.consultar(10L));
    }

    @Test
    void buscaDocumentoConCerosIniciales() {
        when(trabajadores.findAllByNroDocumentoOrderByIdAsc("01234567"))
                .thenReturn(List.of(trabajadorRegistrado()));

        var respuesta = new TrabajadorController(servicio).buscar("01234567", null);

        assertEquals(List.of("01234567"), respuesta.trabajadores().stream()
                .map(TrabajadorResponseDTO::nroDocumento).toList());
        assertNull(respuesta.mensaje());
    }

    @Test
    void devuelveMensajeCuandoNoHayCoincidencias() {
        when(trabajadores.findAllByNroDocumentoOrderByIdAsc("00000000")).thenReturn(List.of());

        var respuesta = new TrabajadorController(servicio).buscar("00000000", null);

        assertTrue(respuesta.trabajadores().isEmpty());
        assertEquals("No se encontraron trabajadores con ese documento", respuesta.mensaje());
    }

    @Test
    void consultaElApellidoSinEspaciosExternos() {
        when(trabajadores.findAllByApellidosContainingOrderByIdAsc("Tor"))
                .thenReturn(List.of(trabajadorRegistrado()));

        var respuesta = new TrabajadorController(servicio).buscar(null, "  Tor  ");

        assertEquals(List.of("Torres"), respuesta.trabajadores().stream()
                .map(TrabajadorResponseDTO::apellidos).toList());
        assertNull(respuesta.mensaje());
    }

    @Test
    void actualizaTrabajadorConSuMismoDocumento() {
        Trabajador trabajador = trabajadorRegistrado();
        when(trabajadores.buscarConBloqueoDeEscritura(9L)).thenReturn(Optional.of(trabajador));
        when(empresa.getId()).thenReturn(7L);
        when(trabajadores.saveAndFlush(trabajador)).thenReturn(trabajador);

        var respuesta = servicio.actualizar(9L, solicitud);

        assertEquals("ana@example.test", respuesta.correo());
        assertEquals("01234567", respuesta.nroDocumento());
        verify(trabajadores).existsByTipoDocumentoAndNroDocumentoAndIdNot(TipoDocumento.DNI, "01234567", 9L);
    }

    @Test
    void rechazaEditarConDocumentoDeOtroTrabajador() {
        Trabajador trabajador = trabajadorRegistrado();
        when(trabajadores.buscarConBloqueoDeEscritura(9L)).thenReturn(Optional.of(trabajador));
        when(empresa.getId()).thenReturn(7L);
        when(trabajadores.existsByTipoDocumentoAndNroDocumentoAndIdNot(TipoDocumento.DNI, "01234567", 9L))
                .thenReturn(true);

        assertThrows(DocumentoDuplicadoException.class, () -> servicio.actualizar(9L, solicitud));
        assertEquals("anterior@example.test", trabajador.getCorreo());
        verify(trabajadores, never()).saveAndFlush(any());
    }

    @Test
    void rechazaEditarTrabajadorInexistente() {
        when(trabajadores.buscarConBloqueoDeEscritura(9L)).thenReturn(Optional.empty());

        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio.actualizar(9L, solicitud));
        verifyNoInteractions(empresas);
    }

    @Test
    void eliminaUnTrabajadorExistente() {
        when(trabajadores.eliminarPorId(9L)).thenReturn(1);

        assertDoesNotThrow(() -> servicio.eliminar(9L));
        verify(trabajadores).eliminarPorId(9L);
    }

    @Test
    void rechazaEliminarTrabajadorInexistente() {
        when(trabajadores.eliminarPorId(9L)).thenReturn(0);

        assertThrows(TrabajadorNoEncontradoException.class, () -> servicio.eliminar(9L));
    }

    @Test
    void traduceLaRestriccionQueProtegeUnaEvaluacionAsociada() {
        var errorSql = new SQLException("Violación de clave foránea", "23000", 1451);
        var restriccion = new ConstraintViolationException("Eliminación rechazada", errorSql, null);
        when(trabajadores.eliminarPorId(9L))
                .thenThrow(new DataIntegrityViolationException("Eliminación rechazada", restriccion));

        assertThrows(TrabajadorConReferenciasException.class, () -> servicio.eliminar(9L));
    }

    private Trabajador trabajadorRegistrado() {
        return new Trabajador(empresa, TipoDocumento.DNI, "01234567", "Ana", "Torres",
                "anterior@example.test", null, null, null);
    }
}
