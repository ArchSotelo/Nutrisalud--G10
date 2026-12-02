package pe.edu.cibertec.nutrisalud.mapper;

import java.time.ZoneOffset;
import org.springframework.stereotype.Component;
import pe.edu.cibertec.nutrisalud.dto.SaltoVerticalResponseDTO;
import pe.edu.cibertec.nutrisalud.entity.EvaluacionSaltoVertical;

@Component
public class SaltoVerticalMapper {
    public SaltoVerticalResponseDTO aRespuesta(EvaluacionSaltoVertical evaluacion) {
        return new SaltoVerticalResponseDTO(evaluacion.getId(), evaluacion.getTrabajador().getId(),
                evaluacion.getUsuario().getId(), evaluacion.getFechaEvaluacion().toInstant(ZoneOffset.UTC),
                evaluacion.getMasaKg(), evaluacion.getAlcancePieCm(), evaluacion.getAlcanceSaltoCm(),
                evaluacion.getAlturaSaltoCm(), evaluacion.getIndicadorRendimiento(), evaluacion.getObservaciones());
    }
}
