package pe.edu.cibertec.nutrisalud.security;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

@Configuration
class DocumentacionSesion {
    @Bean
    OpenApiCustomizer documentarOperacionesDeSesion() {
        var formulario = new ObjectSchema()
                .addProperty("username", new StringSchema().maxLength(80))
                .addProperty("contrasena", new StringSchema().format("password"))
                .addRequiredItem("username")
                .addRequiredItem("contrasena");

        return api -> {
            api.path(ConfiguracionSeguridad.RUTA_LOGIN, new PathItem().post(new Operation()
                    .addTagsItem("Sesión")
                    .summary("Iniciar sesión")
                    .description("Solicita primero GET /api/auth/csrf. Al ingresar, la respuesta devuelve el usuario y su rol.")
                    .requestBody(new RequestBody().required(true)
                            .content(new Content().addMediaType(MediaType.APPLICATION_FORM_URLENCODED_VALUE,
                                    new io.swagger.v3.oas.models.media.MediaType().schema(formulario))))
                    .responses(new ApiResponses()
                            .addApiResponse("200", new ApiResponse().description("Sesión iniciada"))
                            .addApiResponse("401", new ApiResponse().description("Credenciales inválidas"))
                            .addApiResponse("403", new ApiResponse().description("Token CSRF inválido o ausente")))));
            api.path(ConfiguracionSeguridad.RUTA_LOGOUT, new PathItem().post(new Operation()
                    .addTagsItem("Sesión")
                    .summary("Cerrar sesión")
                    .description("Renueva el token con GET /api/auth/csrf antes de cerrar sesión si acabas de ingresar.")
                    .responses(new ApiResponses()
                            .addApiResponse("204", new ApiResponse().description("Sesión cerrada"))
                            .addApiResponse("403", new ApiResponse().description("Token CSRF inválido o ausente")))));
        };
    }
}
