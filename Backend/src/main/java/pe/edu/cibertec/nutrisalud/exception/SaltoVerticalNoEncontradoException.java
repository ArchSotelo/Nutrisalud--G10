package pe.edu.cibertec.nutrisalud.exception;

public class SaltoVerticalNoEncontradoException extends RuntimeException {
    public SaltoVerticalNoEncontradoException(Long id) {
        super("No existe una evaluación de salto vertical con ID " + id);
    }
}
