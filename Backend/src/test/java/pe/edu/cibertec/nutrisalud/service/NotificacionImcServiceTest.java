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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class NotificacionImcServiceTest {
    @Mock JdbcTemplate jdbc;
    @Mock JavaMailSender correo;
    @Mock ResultSet rs;
    NotificacionImcService servicio;

    @BeforeEach void preparar() { servicio = new NotificacionImcService(jdbc, correo, true, "salud@example.test"); }

    @SuppressWarnings("unchecked")
    void datos(boolean verificado, boolean autorizado) throws Exception {
        when(rs.getString(1)).thenReturn("trabajador@example.test");
        when(rs.getString(2)).thenReturn("Ana");
        when(rs.getString(3)).thenReturn("22.86");
        when(rs.getString(4)).thenReturn("NORMAL");
        when(rs.getBoolean(5)).thenReturn(verificado);
        when(rs.getBoolean(6)).thenReturn(autorizado);
        when(rs.getString(7)).thenReturn("trabajador@example.test");
        when(jdbc.query(anyString(), any(RowMapper.class), eq(42L))).thenAnswer(i -> {
            RowMapper<?> mapper = i.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });
    }

    @Test void enviaElImcYRegistraExito() throws Exception {
        datos(true, true);
        servicio.enviar(42L);
        verify(correo).send(argThat((SimpleMailMessage m) -> m.getText().contains("22.86") && m.getText().contains("NORMAL") && m.getTo()[0].equals("trabajador@example.test")));
        verify(jdbc).update(contains("estado_envio='ENVIADO'"), eq(42L));
    }
    @Test void noEnviaSiFaltaAutorizacion() throws Exception {
        datos(true, false);
        servicio.enviar(42L);
        verifyNoInteractions(correo);
        verify(jdbc).update(anyString(), eq("OMITIDO"), anyString(), eq(0), eq(42L));
    }
    @Test void unFalloSmtpQuedaPorVerificarSinExponerElError() throws Exception {
        datos(true, true);
        doThrow(new MailSendException("credencial o detalle privado")).when(correo).send(any(SimpleMailMessage.class));
        servicio.enviar(42L);
        verify(jdbc).update(anyString(), eq("POR_VERIFICAR"), eq("No se pudo confirmar el envío SMTP"), eq(1), eq(42L));
    }
    @Test void notificacionAntiguaSinRegistroTieneEstadoExplicito() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(42L))).thenReturn(List.of());
        assertEquals("SIN_REGISTRO", servicio.consultar(42L).estado());
    }
}
