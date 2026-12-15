package pe.edu.cibertec.nutrisalud.dto;

import pe.edu.cibertec.nutrisalud.entity.TipoDocumento;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;

public record IdentificacionTrabajadorDTO(
        String nombres, String apellidos, TipoDocumento tipoDocumento, String nroDocumento) {

    public static IdentificacionTrabajadorDTO de(Trabajador trabajador) {
        return new IdentificacionTrabajadorDTO(trabajador.getNombres(), trabajador.getApellidos(),
                trabajador.getTipoDocumento(), trabajador.getNroDocumento());
    }
}
