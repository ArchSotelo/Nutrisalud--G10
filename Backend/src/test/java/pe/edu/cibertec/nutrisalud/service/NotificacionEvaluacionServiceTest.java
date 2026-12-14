package pe.edu.cibertec.nutrisalud.service;

import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import pe.edu.cibertec.nutrisalud.exception.EvaluacionImcNoEncontradaException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static pe.edu.cibertec.nutrisalud.service.NotificacionEvaluacionService.Tipo.IMC;

@ExtendWith(MockitoExtension.class)
class NotificacionEvaluacionServiceTest {
    private static final String DESTINATARIO = "trabajador@example.test";

    @Mock JdbcTemplate jdbc;
    @Mock JavaMailSender correo;
    @Mock PlatformTransactionManager transacciones;
    @Mock ResultSet rs;
    NotificacionEvaluacionService servicio;

    @BeforeEach
    void preparar() {
        servicio = new NotificacionEvaluacionService(jdbc, correo, transacciones, true, "salud@example.test");
    }

    @SuppressWarnings("unchecked")
    private void evaluacion(String estado, int intentos, boolean autorizado) throws Exception {
        when(rs.getString("correo")).thenReturn(DESTINATARIO);
        when(rs.getString("nombres")).thenReturn("Ana");
        when(rs.getString("resultado")).thenReturn("22.86");
        when(rs.getString("detalle")).thenReturn("NORMAL");
        when(rs.getBoolean("correo_verificado")).thenReturn(true);
        when(rs.getBoolean("envio_autorizado")).thenReturn(autorizado);
        when(rs.getString("estado_envio")).thenReturn(estado);
        when(rs.getInt("intentos")).thenReturn(intentos);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(42L))).thenAnswer(invocacion -> {
            RowMapper<?> mapper = invocacion.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });
    }

    @Test
    void unaEvaluacionAntiguaSinIntentosPuedeEnviarseTrasVerificarElCorreo() throws Exception {
        evaluacion("POR_VERIFICAR", 0, true);
        var estado = servicio.enviar(IMC, 42L, DESTINATARIO);
        assertEquals("ENVIADO", estado.estado());
        assertEquals(1, estado.intentos());
        verify(correo).send(argThat((SimpleMailMessage mensaje) ->
                mensaje.getText().contains("22.86") && mensaje.getText().contains("NORMAL")
                        && DESTINATARIO.equals(mensaje.getTo()[0])));
    }

    @Test
    void noEnviaSiFaltaAutorizacion() throws Exception {
        evaluacion(null, 0, false);
        assertEquals("OMITIDO", servicio.enviar(IMC, 42L, DESTINATARIO).estado());
        verifyNoInteractions(correo);
    }

    @Test
    void unFalloSmtpQuedaPorVerificarSinExponerElError() throws Exception {
        evaluacion(null, 0, true);
        doThrow(new MailSendException("Detalle privado")).when(correo).send(any(SimpleMailMessage.class));

        var estado = servicio.enviar(IMC, 42L, DESTINATARIO);
        assertEquals("POR_VERIFICAR", estado.estado());
        assertFalse(estado.puedeEnviar());
        assertFalse(estado.mensaje().contains("Detalle privado"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void devuelveNotFoundParaUnaEvaluacionInexistente() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(42L))).thenReturn(List.of());
        assertThrows(EvaluacionImcNoEncontradaException.class, () -> servicio.consultar(IMC, 42L));
    }
}
