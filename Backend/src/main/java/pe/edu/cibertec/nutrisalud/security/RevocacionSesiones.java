package pe.edu.cibertec.nutrisalud.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class RevocacionSesiones {
    private final SessionRegistry sesiones;

    RevocacionSesiones(SessionRegistry sesiones) {
        this.sesiones = sesiones;
    }

    @TransactionalEventListener
    public void revocar(AccesoUsuarioModificado evento) {
        sesiones.getAllPrincipals().stream()
                .filter(principal -> principal instanceof UsuarioAutenticado usuario
                        && usuario.getUsername().equals(evento.username()))
                .flatMap(principal -> sesiones.getAllSessions(principal, false).stream())
                .forEach(SessionInformation::expireNow);
    }
}
