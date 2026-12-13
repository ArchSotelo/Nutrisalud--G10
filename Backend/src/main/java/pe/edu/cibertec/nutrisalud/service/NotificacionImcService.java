package pe.edu.cibertec.nutrisalud.service;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificacionImcService {
    private final JdbcTemplate jdbc;
    private final JavaMailSender correo;
    private final boolean habilitado;
    private final String remitente;

    public NotificacionImcService(JdbcTemplate jdbc, JavaMailSender correo,
            @Value("${nutrisalud.correo.habilitado:false}") boolean habilitado,
            @Value("${nutrisalud.correo.remitente:}") String remitente) {
        this.jdbc = jdbc; this.correo = correo; this.habilitado = habilitado; this.remitente = remitente;
    }

    public record Estado(String estado, int intentos) {}
    private record Datos(String destinatario, String nombre, String imc, String clasificacion,
                         boolean verificado, boolean autorizado, String correoActual) {}

    public Estado consultar(Long idImc) {
        List<Estado> estados = jdbc.query("SELECT estado_envio, intentos FROM notificacion_correo WHERE id_imc = ?",
                (rs, fila) -> new Estado(rs.getString(1), rs.getInt(2)), idImc);
        return estados.isEmpty() ? new Estado("SIN_REGISTRO", 0) : estados.get(0);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviar(Long idImc) {
        List<Datos> filas = jdbc.query("""
                SELECT n.destinatario, t.nombres, e.imc, e.clasificacion,
                       t.correo_verificado, t.envio_autorizado, t.correo
                FROM notificacion_correo n JOIN trabajador t ON n.id_trabajador = t.id_trabajador
                JOIN evaluacion_imc e ON e.id_imc = n.id_imc
                WHERE n.id_imc = ? AND n.estado_envio = 'PENDIENTE' FOR UPDATE
                """, (rs, i) -> new Datos(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getBoolean(5), rs.getBoolean(6), rs.getString(7)), idImc);
        if (filas.isEmpty()) return;
        Datos datos = filas.get(0);
        if (!datos.autorizado() || !datos.verificado() || !datos.destinatario().equals(datos.correoActual())) {
            actualizar(idImc, "OMITIDO", "Correo no autorizado o ya no verificado", false);
            return;
        }
        if (!habilitado || remitente.isBlank()) {
            actualizar(idImc, "FALLIDO", "Servicio de correo no configurado", false);
            return;
        }
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(remitente);
        mensaje.setTo(datos.destinatario());
        mensaje.setSubject("Resultado de evaluación de IMC");
        mensaje.setText("Hola " + datos.nombre() + ":\n\nTu resultado de IMC es " + datos.imc()
                + " kg/m².\nClasificación: " + datos.clasificacion().replace('_', ' ') + ".\n\nNutriSalud");
        try {
            correo.send(mensaje);
            jdbc.update("UPDATE notificacion_correo SET estado_envio='ENVIADO', intentos=intentos+1, fecha_envio=UTC_TIMESTAMP(6), ultimo_error_sanitizado=NULL WHERE id_imc=?", idImc);
        } catch (MailException ex) {
            // Una desconexión puede ocurrir después de que el servidor acepte el mensaje.
            actualizar(idImc, "POR_VERIFICAR", "No se pudo confirmar el envío SMTP", true);
        }
    }

    private void actualizar(Long id, String estado, String error, boolean intento) {
        jdbc.update("UPDATE notificacion_correo SET estado_envio=?, ultimo_error_sanitizado=?, intentos=intentos+? WHERE id_imc=?",
                estado, error, intento ? 1 : 0, id);
    }
}
