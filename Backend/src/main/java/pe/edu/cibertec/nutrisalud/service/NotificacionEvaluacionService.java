package pe.edu.cibertec.nutrisalud.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.cibertec.nutrisalud.exception.EvaluacionImcNoEncontradaException;
import pe.edu.cibertec.nutrisalud.exception.SaltoVerticalNoEncontradoException;

@Service
public class NotificacionEvaluacionService {
    private static final String ENVIO_POR_VERIFICAR =
            "No se ha confirmado la entrega del correo. Verifica el envío antes de intentar otro.";

    private final JdbcTemplate jdbc;
    private final JavaMailSender correo;
    private final TransactionTemplate transacciones;
    private final boolean habilitado;
    private final String remitente;

    public NotificacionEvaluacionService(JdbcTemplate jdbc, JavaMailSender correo,
            PlatformTransactionManager gestorTransacciones,
            @Value("${nutrisalud.correo.habilitado:false}") boolean habilitado,
            @Value("${nutrisalud.correo.remitente:}") String remitente) {
        this.jdbc = jdbc;
        this.correo = correo;
        this.transacciones = new TransactionTemplate(gestorTransacciones);
        this.habilitado = habilitado;
        this.remitente = remitente;
    }

    public enum Tipo {
        IMC("evaluacion_imc", "id_imc", "imc", "clasificacion", "Resultado de evaluación de IMC"),
        SALTO_VERTICAL("evaluacion_salto_vertical", "id_salto", "altura_salto_cm",
                "indicador_rendimiento", "Resultado de prueba de salto vertical");

        private final String tabla;
        private final String columnaId;
        private final String columnaResultado;
        private final String columnaDetalle;
        private final String asunto;

        Tipo(String tabla, String columnaId, String columnaResultado, String columnaDetalle, String asunto) {
            this.tabla = tabla;
            this.columnaId = columnaId;
            this.columnaResultado = columnaResultado;
            this.columnaDetalle = columnaDetalle;
            this.asunto = asunto;
        }
    }

    public record Estado(String estado, String destinatario, boolean puedeEnviar, String mensaje, int intentos) {}

    private record Datos(long idTrabajador, String nombres, String correoActual, boolean verificado,
                         boolean autorizado, String resultado, String detalle, String estado,
                         String destinatarioRegistrado, String error, int intentos) {}

    private record Confirmacion(Estado estado, SimpleMailMessage mensaje) {}

    public Estado consultar(Tipo tipo, Long idEvaluacion) {
        return estado(buscar(tipo, idEvaluacion, false));
    }

    public Estado enviar(Tipo tipo, Long idEvaluacion, String destinatarioConfirmado) {
        Confirmacion confirmacion = transacciones.execute(
                ignorado -> preparar(tipo, idEvaluacion, destinatarioConfirmado));
        if (confirmacion.mensaje() == null) {
            return confirmacion.estado();
        }

        int intentos = confirmacion.estado().intentos();
        try {
            correo.send(confirmacion.mensaje());
        } catch (MailAuthenticationException ex) {
            String mensaje = "No se pudo autenticar el servicio de correo. Revisa su configuración.";
            jdbc.update("""
                    UPDATE notificacion_correo SET estado_envio = 'FALLIDO', ultimo_error_sanitizado = ?
                    WHERE %s = ?
                    """.formatted(tipo.columnaId), mensaje, idEvaluacion);
            return new Estado("FALLIDO", destinatarioConfirmado, true, mensaje, intentos);
        } catch (MailException ex) {
            return confirmacion.estado();
        }

        jdbc.update("""
                UPDATE notificacion_correo
                SET estado_envio = 'ENVIADO', fecha_envio = UTC_TIMESTAMP(6), ultimo_error_sanitizado = NULL
                WHERE %s = ?
                """.formatted(tipo.columnaId), idEvaluacion);
        return new Estado("ENVIADO", destinatarioConfirmado, false, "Correo enviado.", intentos);
    }

    private Confirmacion preparar(Tipo tipo, Long idEvaluacion, String destinatarioConfirmado) {
        Datos datos = buscar(tipo, idEvaluacion, true);
        Estado estado = estado(datos);
        if (!estado.puedeEnviar()) {
            return new Confirmacion(estado, null);
        }
        if (!datos.correoActual().equals(destinatarioConfirmado)) {
            return new Confirmacion(new Estado(estado.estado(), datos.correoActual(), true,
                    "El correo del trabajador cambió. Revisa el nuevo destinatario y vuelve a confirmar.",
                    datos.intentos()), null);
        }
        if (!habilitado || remitente.isBlank()) {
            String mensaje = "El servicio de correo está deshabilitado o sin remitente configurado.";
            registrarIntento(tipo, idEvaluacion, datos, "FALLIDO", mensaje, 0);
            return new Confirmacion(new Estado("FALLIDO", destinatarioConfirmado, true, mensaje, datos.intentos()), null);
        }

        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(remitente);
        mensaje.setTo(datos.correoActual());
        mensaje.setSubject(tipo.asunto);
        mensaje.setText(cuerpoDelCorreo(tipo, datos));

        // Reserva el intento antes de contactar al SMTP, incluso si se interrumpe la confirmación.
        registrarIntento(tipo, idEvaluacion, datos, "POR_VERIFICAR", ENVIO_POR_VERIFICAR, 1);
        return new Confirmacion(new Estado("POR_VERIFICAR", destinatarioConfirmado, false, ENVIO_POR_VERIFICAR,
                datos.intentos() + 1), mensaje);
    }

    private String cuerpoDelCorreo(Tipo tipo, Datos datos) {
        String resultado = switch (tipo) {
            case IMC -> "Tu resultado de IMC es %s kg/m².\nClasificación: %s."
                    .formatted(datos.resultado(), datos.detalle().replace('_', ' '));
            case SALTO_VERTICAL -> """
                    Estos son los resultados de tu prueba de salto vertical.
                    Altura del salto: %s cm
                    Potencia pico estimada: %s W""".formatted(datos.resultado(), datos.detalle());
        };
        return """
                Hola %s,

                %s

                NutriSalud
                """.formatted(datos.nombres(), resultado);
    }

    private Datos buscar(Tipo tipo, Long idEvaluacion, boolean bloquear) {
        String consulta = """
                SELECT t.id_trabajador, t.nombres, t.correo, t.correo_verificado, t.envio_autorizado,
                       e.%s AS resultado, e.%s AS detalle,
                       n.estado_envio, n.destinatario, n.ultimo_error_sanitizado, n.intentos
                FROM %s e
                JOIN trabajador t ON t.id_trabajador = e.id_trabajador
                LEFT JOIN notificacion_correo n ON n.%s = e.%s
                WHERE e.%s = ?
                """.formatted(tipo.columnaResultado, tipo.columnaDetalle, tipo.tabla,
                tipo.columnaId, tipo.columnaId, tipo.columnaId);
        return jdbc.query(bloquear ? consulta + " FOR UPDATE" : consulta, (rs, fila) -> new Datos(
                rs.getLong("id_trabajador"), rs.getString("nombres"), rs.getString("correo"),
                rs.getBoolean("correo_verificado"), rs.getBoolean("envio_autorizado"),
                rs.getString("resultado"), rs.getString("detalle"),
                rs.getString("estado_envio"), rs.getString("destinatario"),
                rs.getString("ultimo_error_sanitizado"), rs.getInt("intentos")), idEvaluacion)
                .stream().findFirst().orElseThrow(() -> switch (tipo) {
                    case IMC -> new EvaluacionImcNoEncontradaException(idEvaluacion);
                    case SALTO_VERTICAL -> new SaltoVerticalNoEncontradoException(idEvaluacion);
                });
    }

    private Estado estado(Datos datos) {
        if ("ENVIADO".equals(datos.estado())) {
            return new Estado("ENVIADO", datos.destinatarioRegistrado(), false, "Correo enviado.", datos.intentos());
        }
        // En el flujo antiguo, POR_VERIFICAR también indicaba correos sin verificar y sin intentos.
        if ("POR_VERIFICAR".equals(datos.estado()) && datos.intentos() > 0) {
            return new Estado("POR_VERIFICAR", datos.destinatarioRegistrado(), false, ENVIO_POR_VERIFICAR, datos.intentos());
        }
        if (!datos.autorizado()) {
            return new Estado("OMITIDO", datos.correoActual(), false, "El trabajador no autorizó el envío de resultados.",
                    datos.intentos());
        }
        if (!datos.verificado()) {
            return new Estado("OMITIDO", datos.correoActual(), false, "El correo del trabajador está pendiente de verificación.",
                    datos.intentos());
        }
        if ("FALLIDO".equals(datos.estado())) {
            return new Estado("FALLIDO", datos.correoActual(), true, datos.error(), datos.intentos());
        }
        return new Estado("PENDIENTE", datos.correoActual(), true, "Correo pendiente de envío.", datos.intentos());
    }

    private void registrarIntento(Tipo tipo, Long idEvaluacion, Datos datos, String estado, String error, int intentos) {
        if (datos.estado() == null) {
            jdbc.update("""
                    INSERT INTO notificacion_correo
                        (id_trabajador, tipo_evaluacion, %s, destinatario, asunto,
                         estado_envio, ultimo_error_sanitizado, intentos)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """.formatted(tipo.columnaId), datos.idTrabajador(), tipo.name(), idEvaluacion,
                    datos.correoActual(), tipo.asunto, estado, error, intentos);
        } else {
            jdbc.update("""
                    UPDATE notificacion_correo
                    SET destinatario = ?, asunto = ?, estado_envio = ?, ultimo_error_sanitizado = ?, intentos = intentos + ?
                    WHERE %s = ?
                    """.formatted(tipo.columnaId), datos.correoActual(), tipo.asunto, estado, error, intentos, idEvaluacion);
        }
    }
}
