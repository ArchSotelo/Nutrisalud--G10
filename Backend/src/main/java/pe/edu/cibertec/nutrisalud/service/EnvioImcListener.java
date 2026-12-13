package pe.edu.cibertec.nutrisalud.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class EnvioImcListener {
    private static final Logger LOG = LoggerFactory.getLogger(EnvioImcListener.class);
    private final NotificacionImcService notificaciones;
    public EnvioImcListener(NotificacionImcService notificaciones) { this.notificaciones = notificaciones; }

    @TransactionalEventListener
    public void procesar(ImcRegistrado evento) {
        try { notificaciones.enviar(evento.idImc()); }
        catch (RuntimeException ex) { LOG.error("No se pudo actualizar el estado de una notificación de IMC"); }
    }
}
