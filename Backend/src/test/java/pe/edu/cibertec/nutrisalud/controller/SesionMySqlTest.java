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
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static pe.edu.cibertec.nutrisalud.controller.CsrfPruebas.csrfEnEncabezado;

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
    private static final String NUEVO = "nuevo-gestion-usuarios";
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
        jdbc.update("DELETE FROM usuario WHERE username IN (?, ?, ?, ?)", ADMIN, MEDICO, INACTIVO, NUEVO);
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
    void medicoPuedeRegistrarTrabajadoresPeroNoEditarlosNiEliminarlos() throws Exception {
        MockHttpSession medico = autenticar(MEDICO);
        String ruc = "00000000936";
        String documento = "00000936";
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa de prueba médica', ?)", ruc);
        Long empresa = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, ruc);
        String datos = """
                {"idEmpresa":%s,"tipoDocumento":"DNI","nroDocumento":"%s","nombres":"Ana",
                 "apellidos":"Prueba","correo":"registro-medico@example.test"}
                """.formatted(empresa, documento);
        try {
            mvc.perform(post("/api/trabajadores").session(medico).contentType(APPLICATION_JSON).content(datos))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/trabajadores").session(medico).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.nroDocumento").value(documento));

            Long id = jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE id_empresa = ? AND nro_documento = ?",
                    Long.class, empresa, documento);
            mvc.perform(get("/api/trabajadores/{id}", id).session(medico)).andExpect(status().isOk());
            mvc.perform(put("/api/trabajadores/{id}", id).session(medico).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/trabajadores/{id}", id).session(medico).with(csrfEnEncabezado()))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM trabajador WHERE id_empresa = ? AND nro_documento = ?", empresa, documento);
            jdbc.update("DELETE FROM empresa WHERE id_empresa = ?", empresa);
        }
    }

    @Test
    void listaEmpresasPorRazonSocialParaLosDosRoles() throws Exception {
        String rucAlfa = "00000000931";
        String rucBeta = "00000000932";
        jdbc.update("INSERT INTO empresa (razon_social, ruc, estado) VALUES (?, ?, false), (?, ?, true)",
                "Beta catálogo", rucBeta, "Alfa catálogo", rucAlfa);
        try {
            Long alfaId = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, rucAlfa);
            Long betaId = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, rucBeta);
            String filtro = "$[?(@.ruc == '" + rucAlfa + "' || @.ruc == '" + rucBeta + "')]";

            mvc.perform(get("/api/empresas")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/empresas").session(autenticar(ADMIN)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(filtro + ".razonSocial").value(contains("Alfa catálogo", "Beta catálogo")))
                    .andExpect(jsonPath(filtro + ".idEmpresa").value(contains(alfaId.intValue(), betaId.intValue())));
            mvc.perform(get("/api/empresas").session(autenticar(MEDICO)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(filtro + ".ruc").value(contains(rucAlfa, rucBeta)))
                    .andExpect(jsonPath(filtro + ".estado").value(contains(true, false)));
        } finally {
            jdbc.update("DELETE FROM empresa WHERE ruc IN (?, ?)", rucAlfa, rucBeta);
        }
    }

    @Test
    void administraEmpresasConValidacionDeRuc() throws Exception {
        String ruc = "00000000933";
        MockHttpSession admin = autenticar(ADMIN);
        String datos = """
                {"razonSocial":"  Empresa de prueba  ","ruc":"%s","sector":"  Salud  ",
                 "direccion":"Av. Lima 123","telefono":"555-0100","estado":true}
                """.formatted(ruc);
        try {
            mvc.perform(post("/api/empresas").session(admin).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos.replace(ruc, "123")))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/empresas").session(admin).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.razonSocial").value("Empresa de prueba"))
                    .andExpect(jsonPath("$.sector").value("Salud"));
            mvc.perform(post("/api/empresas").session(admin).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos))
                    .andExpect(status().isConflict());

            Long id = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, ruc);
            mvc.perform(get("/api/empresas/gestion").session(admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.ruc == '" + ruc + "')].estado").value(contains(true)));
            mvc.perform(put("/api/empresas/{id}", id).session(admin).with(csrfEnEncabezado())
                            .contentType(APPLICATION_JSON).content(datos.replace("true", "false")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value(false));
            mvc.perform(get("/api/empresas/{id}", id).session(admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.telefono").value("555-0100"))
                    .andExpect(jsonPath("$.estado").value(false));
            mvc.perform(delete("/api/empresas/{id}", id).session(admin).with(csrfEnEncabezado()))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/empresas/{id}", id).session(admin)).andExpect(status().isNotFound());
        } finally {
            jdbc.update("DELETE FROM empresa WHERE ruc = ?", ruc);
        }
    }

    @Test
    void exigeAdministradorParaGestionarEmpresas() throws Exception {
        MockHttpSession medico = autenticar(MEDICO);
        mvc.perform(get("/api/empresas/gestion").session(medico)).andExpect(status().isForbidden());
        mvc.perform(get("/api/empresas/1").session(medico)).andExpect(status().isForbidden());
        mvc.perform(post("/api/empresas").session(medico).with(csrfEnEncabezado()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/empresas/1").session(medico).with(csrfEnEncabezado()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/empresas/1").session(medico).with(csrfEnEncabezado()))
                .andExpect(status().isForbidden());
    }

    @Test
    void impideEliminarEmpresaConTrabajadores() throws Exception {
        String ruc = "00000000934";
        String documento = "00000934";
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa vinculada', ?)", ruc);
        Long id = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, ruc);
        try {
            jdbc.update("""
                    INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                    VALUES (?, ?, 'Trabajador', 'Prueba', 'trabajador-empresa@example.test')
                    """, id, documento);
            mvc.perform(delete("/api/empresas/{id}", id).session(autenticar(ADMIN)).with(csrfEnEncabezado()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "La empresa tiene trabajadores asociados. Puedes desactivarla desde Editar."));
        } finally {
            jdbc.update("DELETE FROM trabajador WHERE id_empresa = ? AND nro_documento = ?", id, documento);
            jdbc.update("DELETE FROM empresa WHERE id_empresa = ?", id);
        }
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

    @Test
    void elAdministradorCreaCuentasSinExponerLaContrasenaYRechazaDuplicados() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        crearUsuario(admin, NUEVO).andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(NUEVO))
                .andExpect(jsonPath("$.rol").value("MEDICO"))
                .andExpect(jsonPath("$.contrasena").doesNotExist())
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist());
        crearUsuario(admin, NUEVO).andExpect(status().isConflict());

        String hash = jdbc.queryForObject("SELECT contrasena_hash FROM usuario WHERE username = ?", String.class, NUEVO);
        assertNotEquals(CLAVE, hash);
        assertTrue(encoder.matches(CLAVE, hash));
        iniciar(NUEVO, CLAVE).andExpect(status().isOk());
        mvc.perform(get("/api/usuarios").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username == '" + NUEVO + "')].estado").value(contains(true)))
                .andExpect(jsonPath("$[*].contrasenaHash").doesNotExist());
    }

    @Test
    void alDesactivarYReactivarLaCuentaLaSesionAnteriorNoSeRecupera() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        MockHttpSession medico = autenticar(MEDICO);
        Long id = idUsuario(MEDICO);

        cambiarAcceso(admin, id, "MEDICO", false).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));
        iniciar(MEDICO, CLAVE).andExpect(status().isUnauthorized());
        cambiarAcceso(admin, id, "MEDICO", true).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(medico)).andExpect(status().isUnauthorized());
        iniciar(MEDICO, CLAVE).andExpect(status().isOk());
    }

    @Test
    void cambiarElRolRevocaLaSesionYAplicaLosPermisosAlVolverAIngresar() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        MockHttpSession medico = autenticar(MEDICO);

        mvc.perform(get("/api/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").session(medico)).andExpect(status().isForbidden());
        crearUsuario(medico, NUEVO).andExpect(status().isForbidden());
        cambiarAcceso(medico, idUsuario(ADMIN), "MEDICO", false).andExpect(status().isForbidden());
        cambiarAcceso(admin, idUsuario(ADMIN), "MEDICO", false).andExpect(status().isConflict());
        cambiarAcceso(admin, idUsuario(MEDICO), "ADMIN", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN"));
        mvc.perform(get("/api/usuarios").session(medico)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios").session(autenticar(MEDICO))).andExpect(status().isOk());
    }

    @Test
    void dosAdministradoresNoPuedenDesactivarseEntreSi() throws Exception {
        jdbc.update("UPDATE usuario SET rol = 'ADMIN' WHERE username = ?", MEDICO);
        MockHttpSession primera = autenticar(ADMIN);
        MockHttpSession segunda = autenticar(MEDICO);
        Long primerId = idUsuario(ADMIN);
        Long segundoId = idUsuario(MEDICO);
        CountDownLatch inicio = new CountDownLatch(1);

        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(() -> {
                inicio.await();
                return cambiarAcceso(primera, segundoId, "ADMIN", false).andReturn().getResponse().getStatus();
            });
            var segundo = ejecutor.submit(() -> {
                inicio.await();
                return cambiarAcceso(segunda, primerId, "ADMIN", false).andReturn().getResponse().getStatus();
            });
            inicio.countDown();
            List<Integer> respuestas = List.of(primero.get(10, TimeUnit.SECONDS), segundo.get(10, TimeUnit.SECONDS));
            assertTrue(respuestas.contains(200));
            assertTrue(respuestas.contains(401) || respuestas.contains(403));
        }
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuario WHERE id_usuario IN (?, ?) AND estado = TRUE", Integer.class,
                primerId, segundoId));
    }

    @Test
    void editaDatosDeLaCuentaYRevocaLaSesionAlCambiarElUsuario() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        MockHttpSession medico = autenticar(MEDICO);
        Long id = idUsuario(MEDICO);
        mvc.perform(get("/api/usuarios/{id}", id).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(MEDICO));

        mvc.perform(put("/api/usuarios/{id}", id).session(admin).with(csrfEnEncabezado())
                        .contentType(APPLICATION_JSON).content("""
                                {"nombres":"Ana","apellidos":"Prueba","correo":"nuevo@example.test",
                                 "username":"%s","rol":"MEDICO","estado":true}
                                """.formatted(NUEVO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(NUEVO))
                .andExpect(jsonPath("$.nombres").value("Ana"));
        mvc.perform(get("/api/auth/me").session(medico)).andExpect(status().isUnauthorized());
        iniciar(NUEVO, CLAVE).andExpect(status().isOk());
    }

    @Test
    void eliminaUnaCuentaSinReferenciasYBloqueaSuSesion() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        MockHttpSession medico = autenticar(MEDICO);
        Long id = idUsuario(MEDICO);
        eliminarUsuario(medico, idUsuario(ADMIN)).andExpect(status().isForbidden());
        eliminarUsuario(admin, idUsuario(ADMIN)).andExpect(status().isConflict());
        eliminarUsuario(admin, id).andExpect(status().isNoContent());
        eliminarUsuario(admin, id).andExpect(status().isNotFound());
        mvc.perform(get("/api/auth/me").session(medico)).andExpect(status().isUnauthorized());
    }

    @Test
    void impideEliminarCuentaConAuditoria() throws Exception {
        MockHttpSession admin = autenticar(ADMIN);
        Long id = idUsuario(MEDICO);
        jdbc.update("""
                INSERT INTO auditoria (id_usuario, evento, tipo_recurso, resultado)
                VALUES (?, 'PRUEBA', 'usuario', 'OK')
                """, id);
        try {
            eliminarUsuario(admin, id).andExpect(status().isConflict());
            mvc.perform(get("/api/usuarios/{id}", id).session(admin)).andExpect(status().isOk());
        } finally {
            jdbc.update("DELETE FROM auditoria WHERE id_usuario = ?", id);
        }
    }

    private ResultActions eliminarUsuario(MockHttpSession sesion, Long id) throws Exception {
        return mvc.perform(delete("/api/usuarios/{id}", id).session(sesion).with(csrfEnEncabezado()));
    }

    private Long idUsuario(String username) {
        return jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE username = ?", Long.class, username);
    }

    private ResultActions crearUsuario(MockHttpSession sesion, String username) throws Exception {
        return mvc.perform(post("/api/usuarios").session(sesion).with(csrfEnEncabezado())
                .contentType(APPLICATION_JSON).content("""
                        {
                          "nombres": "Usuario", "apellidos": "Prueba", "username": "%s",
                          "correo": "%s", "contrasena": "%s", "rol": "MEDICO", "estado": true
                        }
                        """.formatted(username, username + DOMINIO_PRUEBAS, CLAVE)));
    }

    private ResultActions cambiarAcceso(MockHttpSession sesion, Long id, String rol, boolean estado) throws Exception {
        return mvc.perform(put("/api/usuarios/{id}/acceso", id).session(sesion).with(csrfEnEncabezado())
                .contentType(APPLICATION_JSON).content("""
                        {"rol": "%s", "estado": %s}
                        """.formatted(rol, estado)));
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
