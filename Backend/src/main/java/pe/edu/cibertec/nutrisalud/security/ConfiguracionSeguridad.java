package pe.edu.cibertec.nutrisalud.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import pe.edu.cibertec.nutrisalud.dto.SesionResponseDTO;
import pe.edu.cibertec.nutrisalud.repository.UsuarioRepository;

import java.io.IOException;

@Configuration
public class ConfiguracionSeguridad {
    static final String RUTA_LOGIN = "/api/auth/login";
    static final String RUTA_LOGOUT = "/api/auth/logout";
    private static final String TRABAJADORES = "/api/trabajadores/**";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    UserDetailsService usuariosParaAutenticacion(UsuarioRepository usuarios) {
        return username -> {
            String identificador = username.strip();
            if (identificador.isEmpty() || identificador.length() > 80) {
                throw new UsernameNotFoundException("Credenciales inválidas");
            }
            return usuarios.findByUsername(identificador)
                    .map(usuario -> new UsuarioAutenticado(usuario.getId(), usuario.getUsername(), usuario.getCorreo(),
                            usuario.getContrasenaHash(), usuario.getRol(), usuario.isEstado()))
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
        };
    }

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http, ObjectMapper json, SessionRegistry sesiones) throws Exception {
        CookieCsrfTokenRepository tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));

        http
                .csrf(csrf -> csrf.csrfTokenRepository(tokens).csrfTokenRequestHandler(new ManejadorTokenCsrf()))
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.maximumSessions(-1)
                        .sessionRegistry(sesiones)
                        .expiredSessionStrategy(evento -> problema(json, evento.getResponse(), HttpStatus.UNAUTHORIZED,
                                "El acceso de tu cuenta cambió. Inicia sesión de nuevo")))
                .authorizeHttpRequests(acceso -> acceso
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/empresas").hasAnyRole("ADMIN", "MEDICO")
                        .requestMatchers("/api/empresas", "/api/empresas/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, TRABAJADORES).hasAnyRole("ADMIN", "MEDICO")
                        .requestMatchers(HttpMethod.POST, "/api/trabajadores").hasAnyRole("ADMIN", "MEDICO")
                        .requestMatchers(HttpMethod.POST, "/api/trabajadores/*/correo/verificacion").hasAnyRole("ADMIN", "MEDICO")
                        .requestMatchers(HttpMethod.PUT, "/api/trabajadores/*/correo/autorizacion").hasAnyRole("ADMIN", "MEDICO")
                        .requestMatchers(TRABAJADORES).hasRole("ADMIN")
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/evaluaciones").hasRole("MEDICO")
                        .requestMatchers("/api/evaluaciones-imc/**", "/api/evaluaciones-salto-vertical/**")
                        .hasRole("MEDICO")
                        .anyRequest().denyAll())
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint((request, response, ex) ->
                                problema(json, response, HttpStatus.UNAUTHORIZED, "Inicia sesión para acceder"))
                        .accessDeniedHandler((request, response, ex) ->
                                problema(json, response, HttpStatus.FORBIDDEN, "Acceso denegado")))
                .formLogin(login -> login
                        .loginProcessingUrl(RUTA_LOGIN)
                        .usernameParameter("username")
                        .passwordParameter("contrasena")
                        .successHandler((request, response, autenticacion) -> {
                            var usuario = (UsuarioAutenticado) autenticacion.getPrincipal();
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            json.writeValue(response.getOutputStream(), SesionResponseDTO.de(usuario));
                        })
                        .failureHandler((request, response, ex) ->
                                problema(json, response, HttpStatus.UNAUTHORIZED, "Credenciales inválidas"))
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl(RUTA_LOGOUT)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

        return http.build();
    }

    private void problema(ObjectMapper json, HttpServletResponse response, HttpStatus estado, String mensaje)
            throws IOException {
        response.setStatus(estado.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(estado, mensaje));
    }
}
