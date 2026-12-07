package pe.edu.cibertec.nutrisalud.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

final class ManejadorTokenCsrf implements CsrfTokenRequestHandler {
    private final CsrfTokenRequestHandler encabezado = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler formulario = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> token) {
        formulario.handle(request, response, token);
        token.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
        if (StringUtils.hasText(request.getHeader(token.getHeaderName()))) {
            return encabezado.resolveCsrfTokenValue(request, token);
        }
        return formulario.resolveCsrfTokenValue(request, token);
    }
}
