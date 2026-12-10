package pe.edu.cibertec.nutrisalud.exception;

import org.springframework.http.HttpStatus;

public class GestionUsuarioException extends RuntimeException {
    private final HttpStatus estado;

    public GestionUsuarioException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
