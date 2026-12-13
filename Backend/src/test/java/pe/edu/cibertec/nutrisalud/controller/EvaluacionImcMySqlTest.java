package pe.edu.cibertec.nutrisalud.controller;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static pe.edu.cibertec.nutrisalud.controller.CsrfPruebas.csrfEnEncabezado;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*/nutrisalud_v4_test(\\?.*)?")
class EvaluacionImcMySqlTest {
    private static final String RUC = "00000000993";
    private static final String CORREO_MEDICO = "medico.hu03@example.test";
    private static final String DOCUMENTO = "00129003";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    private Long trabajador;
    private Long medico;

    @BeforeEach
    void preparar() {
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa HU03', ?)", RUC);
        Long empresa = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, RUC);
        jdbc.update("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Ana', 'Prueba', 'ana.hu03@example.test')
                """, empresa, DOCUMENTO);
        trabajador = jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE id_empresa = ?",
                Long.class, empresa);

        jdbc.update("""
                INSERT INTO usuario (nombres, apellidos, correo, contrasena_hash, rol)
                VALUES ('Médico', 'Prueba', ?, 'prueba', 'MEDICO')
                """, CORREO_MEDICO);
        medico = jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE correo = ?", Long.class, CORREO_MEDICO);
    }

    @AfterEach
    void limpiar() {
        if (trabajador != null) {
            jdbc.update("DELETE FROM notificacion_correo WHERE id_trabajador = ?", trabajador);
            jdbc.update("DELETE FROM evaluacion_imc WHERE id_trabajador = ?", trabajador);
            jdbc.update("DELETE FROM trabajador WHERE id_trabajador = ?", trabajador);
        }
        if (medico != null) {
            jdbc.update("DELETE FROM usuario WHERE id_usuario = ?", medico);
        }
        jdbc.update("DELETE FROM empresa WHERE ruc = ?", RUC);
    }

    @Test
    void guardaNotificacionEInformaSiNoEstaAutorizado() throws Exception {
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                .content(solicitud(trabajador, medico, "70", "1.75"))).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("SELECT id_imc FROM evaluacion_imc WHERE id_trabajador = ?", Long.class, trabajador);
        ejecutar(get("/api/evaluaciones-imc/{id}/notificacion", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("OMITIDO"))
                .andExpect(jsonPath("$.intentos").value(0));
    }

    @Test
    void guardaEvaluacionAunqueSmtpNoEsteConfigurado() throws Exception {
        jdbc.update("UPDATE trabajador SET correo_verificado = TRUE, envio_autorizado = TRUE WHERE id_trabajador = ?", trabajador);
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                .content(solicitud(trabajador, medico, "70", "1.75"))).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("SELECT id_imc FROM evaluacion_imc WHERE id_trabajador = ?", Long.class, trabajador);
        ejecutar(get("/api/evaluaciones-imc/{id}/notificacion", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("FALLIDO"));
    }

    @Test
    void listaEvaluacionesRecientesConLimiteYOrden() throws Exception {
        for (int i = 0; i < 21; i++) {
            jdbc.update("""
                    INSERT INTO evaluacion_imc
                        (id_trabajador, id_usuario, fecha_evaluacion, peso_kg, talla_m, imc, clasificacion)
                    VALUES (?, ?, TIMESTAMPADD(MINUTE, ?, '2026-01-01 12:00:00'), 70, 1.75, 22.86, 'NORMAL')
                    """, trabajador, medico, i);
        }

        ejecutar(get("/api/evaluaciones-imc/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20))
                .andExpect(jsonPath("$[0].trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$[0].fechaEvaluacion").value("2026-01-01T12:20:00Z"))
                .andExpect(jsonPath("$[19].fechaEvaluacion").value("2026-01-01T12:01:00Z"));
    }

    @ParameterizedTest
    @CsvSource({
            "73, 1.75, 23.84, NORMAL",
            "73.98, 2.00, 18.50, NORMAL",
            "73.97, 2.00, 18.49, BAJO_PESO",
            "100, 2, 25.00, SOBREPESO",
            "120, 2, 30.00, OBESIDAD"
    })
    void calculaClasificaYGuarda(String peso, String talla, String esperado, String clasificacion) throws Exception {
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, peso, talla)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idImc").isNumber())
                .andExpect(jsonPath("$.idTrabajador").value(trabajador))
                .andExpect(jsonPath("$.idUsuario").value(medico))
                .andExpect(jsonPath("$.trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$.trabajador.apellidos").value("Prueba"))
                .andExpect(jsonPath("$.fechaEvaluacion").isString())
                .andExpect(jsonPath("$.imc").value(Double.parseDouble(esperado)))
                .andExpect(jsonPath("$.clasificacion").value(clasificacion));

        BigDecimal guardado = jdbc.queryForObject("SELECT imc FROM evaluacion_imc WHERE id_trabajador = ?",
                BigDecimal.class, trabajador);
        assertEquals(new BigDecimal(esperado), guardado);
    }

    @ParameterizedTest
    @CsvSource({
            "null, 1.75", "70, null", "29.99, 1.75", "300.01, 1.75",
            "70, 0", "70, 2.51", "70.123, 1.75", "70, 1.755", "'\"\"', 1.75"
    })
    void rechazaMedidasInvalidas(String peso, String talla) throws Exception {
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, peso, talla)))
                .andExpect(status().isBadRequest());
        verificarSinEvaluaciones();
    }

    @Test
    void rechazaReferenciasInvalidas() throws Exception {
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(Long.MAX_VALUE, medico, "70", "1.75")))
                .andExpect(status().isNotFound());
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, Long.MAX_VALUE, "70", "1.75")))
                .andExpect(status().isForbidden());

        jdbc.update("UPDATE usuario SET estado = FALSE WHERE id_usuario = ?", medico);
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "70", "1.75")))
                .andExpect(status().isNotFound());

        jdbc.update("UPDATE usuario SET estado = TRUE, rol = 'ADMIN' WHERE id_usuario = ?", medico);
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "70", "1.75")))
                .andExpect(status().isNotFound());
        verificarSinEvaluaciones();
    }

    @Test
    void consultaResultadoGuardadoEIdentificaAlTrabajador() throws Exception {
        jdbc.update("""
                INSERT INTO evaluacion_imc
                    (id_trabajador, id_usuario, peso_kg, talla_m, imc, clasificacion)
                VALUES (?, ?, 100, 2, 25.00, 'SOBREPESO')
                """, trabajador, medico);
        Long id = jdbc.queryForObject("SELECT id_imc FROM evaluacion_imc WHERE id_trabajador = ?",
                Long.class, trabajador);

        ejecutar(get("/api/evaluaciones-imc/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idImc").value(id))
                .andExpect(jsonPath("$.imc").value(25.0))
                .andExpect(jsonPath("$.clasificacion").value("SOBREPESO"))
                .andExpect(jsonPath("$.idTrabajador").value(trabajador))
                .andExpect(jsonPath("$.trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$.trabajador.apellidos").value("Prueba"));
    }

    @Test
    void devuelve404ParaUnaEvaluacionInexistente() throws Exception {
        ejecutar(get("/api/evaluaciones-imc/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No existe una evaluación de IMC con ID " + Long.MAX_VALUE));
    }

    @Test
    void recuperaEvaluacionesDeEseTrabajadorEnOrdenCronologicoInverso() throws Exception {
        jdbc.update("""
                INSERT INTO evaluacion_imc
                    (id_trabajador, id_usuario, fecha_evaluacion, peso_kg, talla_m, imc, clasificacion)
                VALUES (?, ?, '2000-01-01 10:00:00', 100, 2, 25.00, 'SOBREPESO'),
                       (?, ?, '2000-01-01 10:00:00', 120, 2, 30.00, 'OBESIDAD')
                """, trabajador, medico, trabajador, medico);
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "73", "1.75")))
                .andExpect(status().isCreated());

        Long empresa = jdbc.queryForObject("SELECT id_empresa FROM trabajador WHERE id_trabajador = ?",
                Long.class, trabajador);
        String otroDocumento = "00129004";
        jdbc.update("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Otro', 'Trabajador', 'otro.hu05@example.test')
                """, empresa, otroDocumento);
        Long otroTrabajador = jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE nro_documento = ?",
                Long.class, otroDocumento);
        try {
            ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                            .content(solicitud(otroTrabajador, medico, "80", "2")))
                    .andExpect(status().isCreated());

            ejecutar(get("/api/evaluaciones-imc/trabajador/{idTrabajador}", trabajador))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].idTrabajador").value(trabajador))
                    .andExpect(jsonPath("$[0].imc").value(23.84))
                    .andExpect(jsonPath("$[0].fechaEvaluacion").isString())
                    .andExpect(jsonPath("$[1].imc").value(30.0))
                    .andExpect(jsonPath("$[2].imc").value(25.0))
                    .andExpect(jsonPath("$[2].fechaEvaluacion").value("2000-01-01T10:00:00Z"));
        } finally {
            jdbc.update("DELETE FROM notificacion_correo WHERE id_trabajador = ?", otroTrabajador);
            jdbc.update("DELETE FROM evaluacion_imc WHERE id_trabajador = ?", otroTrabajador);
            jdbc.update("DELETE FROM trabajador WHERE id_trabajador = ?", otroTrabajador);
        }
    }

    @Test
    void historialVacioParaUnTrabajadorSinEvaluaciones() throws Exception {
        ejecutar(get("/api/evaluaciones-imc/trabajador/{idTrabajador}", trabajador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void historialDevuelve404SiElTrabajadorNoExiste() throws Exception {
        ejecutar(get("/api/evaluaciones-imc/trabajador/{idTrabajador}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Trabajador no encontrado"));
    }

    private void verificarSinEvaluaciones() {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM evaluacion_imc WHERE id_trabajador = ?",
                Integer.class, trabajador));
    }

    private String solicitud(Long idTrabajador, Long idUsuario, String peso, String talla) {
        return """
                {"idTrabajador": %d, "idUsuario": %d, "pesoKg": %s, "tallaM": %s}
                """.formatted(idTrabajador, idUsuario, peso, talla);
    }

    private ResultActions ejecutar(MockHttpServletRequestBuilder peticion) throws Exception {
        var usuario = new UsuarioAutenticado(medico, "medico-prueba", CORREO_MEDICO, "prueba", "MEDICO", true);
        return mvc.perform(peticion.with(user(usuario)).with(csrfEnEncabezado()));
    }
}
