package pe.edu.cibertec.nutrisalud.controller;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

final class CsrfPruebas {
    private CsrfPruebas() {
    }

    static RequestPostProcessor csrfEnEncabezado() {
        return solicitud -> {
            String token = UUID.randomUUID().toString();
            solicitud.setCookies(new Cookie("XSRF-TOKEN", token));
            solicitud.addHeader("X-XSRF-TOKEN", token);
            return solicitud;
        };
    }
}
