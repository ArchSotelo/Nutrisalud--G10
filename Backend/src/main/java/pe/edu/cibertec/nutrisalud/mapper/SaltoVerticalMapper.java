package pe.edu.cibertec.nutrisalud.mapper;

import java.time.ZoneOffset;
import org.springframework.stereotype.Component;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO.IdentificacionTrabajador;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;

@Component
public class SaltoVerticalMapper {
    public SaltoVerticalResponseDTO aRespuesta(EvaluacionSaltoVertical evaluacion) {
        Trabajador trabajador = evaluacion.getTrabajador();
        IdentificacionTrabajador identificacion = new IdentificacionTrabajador(
                trabajador.getNombres(), trabajador.getApellidos());

        return new SaltoVerticalResponseDTO(evaluacion.getId(), trabajador.getId(),
                evaluacion.getUsuario().getId(), evaluacion.getFechaEvaluacion().toInstant(ZoneOffset.UTC),
                evaluacion.getMasaKg(), evaluacion.getAlcancePieCm(), evaluacion.getAlcanceSaltoCm(),
                evaluacion.getAlturaSaltoCm(), evaluacion.getIndicadorRendimiento(), evaluacion.getObservaciones(),
                identificacion);
    }
}
