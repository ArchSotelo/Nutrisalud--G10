package pe.edu.cibertec.nutrisalud;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@OpenAPIDefinition(info = @Info(title = "NutriSalud API",
        description = "Gestión de trabajadores y evaluaciones de salud ocupacional"))
public class NutriSaludApplication {

    public static void main(String[] args) {
        SpringApplication.run(NutriSaludApplication.class, args);
    }
}
