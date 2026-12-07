package pe.edu.cibertec.nutrisalud.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*/nutrisalud_v4_test(\\?.*)?")
class SesionMySqlTest {
    private static final String ADMIN = "admin-hu15";
    private static final String MEDICO = "medico-hu15";
    private static final String INACTIVO = "inactivo-hu15";
    private static final String DOMINIO_PRUEBAS = "@example.test";
    private static final String CLAVE = "clave de pruebas HU15";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder encoder;

    @BeforeEach
    void guardarUsuarios() {
        String hash = encoder.encode(CLAVE);
        guardar(ADMIN, hash, "ADMIN", true);
        guardar(MEDICO, hash, "MEDICO", true);
        guardar(INACTIVO, hash, "MEDICO", false);
    }

    @AfterEach
    void limpiarUsuarios() {
        jdbc.update("DELETE FROM usuario WHERE username IN (?, ?, ?)", ADMIN, MEDICO, INACTIVO);
    }

    @Test
    void soloAceptaCredencialesValidasDeUsuariosActivos() throws Exception {
        mvc.perform(get("/api/trabajadores")).andExpect(status().isUnauthorized());
        iniciar(ADMIN, "incorrecta").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas"));
        iniciar(INACTIVO, CLAVE).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas"));
        iniciar("desconocido", CLAVE).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas"));
        iniciar(ADMIN + DOMINIO_PRUEBAS, CLAVE).andExpect(status().isUnauthorized());
        iniciar(ADMIN, CLAVE).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(ADMIN))
                .andExpect(jsonPath("$.correo").value(ADMIN + DOMINIO_PRUEBAS))
                .andExpect(jsonPath("$.rol").value("ADMIN"))
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist());
    }

    @Test
    void cadaRolSoloAccedeASusOperaciones() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        MockHttpSession medico = autenticar(MEDICO);

        mvc.perform(get("/api/auth/me").session(medico)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("MEDICO"))
                .andExpect(jsonPath("$.username").value(MEDICO));
        mvc.perform(get("/api/trabajadores").session(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/trabajadores").session(medico)).andExpect(status().isOk());
        mvc.perform(get("/api/evaluaciones-imc/{id}", Long.MAX_VALUE).session(admin))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/evaluaciones-salto-vertical/{id}", Long.MAX_VALUE).session(medico))
                .andExpect(status().isNotFound());

        Cookie token = csrf();
        mvc.perform(delete("/api/trabajadores/{id}", Long.MAX_VALUE)
                        .session(medico).cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/trabajadores/{id}", Long.MAX_VALUE)
                        .session(admin).cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isNotFound());
    }

    @Test
    void cerrarSesionInvalidaElAccesoYRequiereCsrf() throws Exception {
        MockHttpSession sesion = autenticar(MEDICO);
        mvc.perform(post("/api/auth/logout").session(sesion)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(sesion)).andExpect(status().isOk());

        Cookie token = csrf();
        mvc.perform(post("/api/auth/logout").session(sesion)
                        .cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isNoContent());
        assertTrue(sesion.isInvalid());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/evaluaciones-imc/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void documentaElInicioYCierreEnOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.requestBody.content"
                        + "['application/x-www-form-urlencoded'].schema.properties.username").exists())
                .andExpect(jsonPath("$.paths['/api/auth/logout'].post").exists());
    }

    private void guardar(String username, String hash, String rol, boolean activo) {
        jdbc.update("""
                INSERT INTO usuario (nombres, apellidos, correo, username, contrasena_hash, rol, estado)
                VALUES ('Usuario', 'HU15', ?, ?, ?, ?, ?)
                """, username + DOMINIO_PRUEBAS, username, hash, rol, activo);
    }

    private Cookie csrf() throws Exception {
        var resultado = mvc.perform(get("/api/auth/csrf")).andExpect(status().isNoContent())
                .andReturn().getResponse();
        Cookie token = resultado.getCookie("XSRF-TOKEN");
        assertNotNull(token);
        return token;
    }

    private ResultActions iniciar(String username, String clave) throws Exception {
        Cookie token = csrf();
        return mvc.perform(post("/api/auth/login").contentType(APPLICATION_FORM_URLENCODED)
                .param("username", username).param("contrasena", clave)
                .cookie(token).header("X-XSRF-TOKEN", token.getValue()));
    }

    private MockHttpSession autenticar(String username) throws Exception {
        var solicitud = iniciar(username, CLAVE).andExpect(status().isOk()).andReturn().getRequest();
        return (MockHttpSession) solicitud.getSession(false);
    }
}
