package pe.edu.cibertec.nutrisalud.controller;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static pe.edu.cibertec.nutrisalud.controller.CsrfPruebas.csrfEnEncabezado;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "nutrisalud.correo.habilitado=true",
        "nutrisalud.correo.remitente=nutrisalud@example.test"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*/nutrisalud_v4_test(\\?.*)?")
class EvaluacionImcMySqlTest {
    private static final String RUC = "00000000993";
    private static final String CORREO_MEDICO = "medico.hu03@example.test";
    private static final String DOCUMENTO = "00129003";
    private static final String CORREO_TRABAJADOR = "ana.hu03@example.test";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private JavaMailSender correo;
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
    void informaSiElEnvioNoEstaAutorizado() throws Exception {
        long id = registrarImc();
        ejecutar(get("/api/evaluaciones-imc/{id}/notificacion", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("OMITIDO"))
                .andExpect(jsonPath("$.intentos").value(0));
        confirmarEnvio(id)
                .andExpect(jsonPath("$.estado").value("OMITIDO"))
                .andExpect(jsonPath("$.puedeEnviar").value(false));
        verifyNoInteractions(correo);
    }

    @Test
    void guardaImcSinEnviarCorreoYLoEnviaUnaVezAlConfirmar() throws Exception {
        jdbc.update("UPDATE trabajador SET correo_verificado = TRUE, envio_autorizado = TRUE WHERE id_trabajador = ?", trabajador);
        long id = registrarImc();
        ejecutar(get("/api/evaluaciones-imc/{id}/notificacion", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.destinatario").value(CORREO_TRABAJADOR));
        verifyNoInteractions(correo);

        confirmarEnvio(id).andExpect(jsonPath("$.estado").value("ENVIADO"));
        confirmarEnvio(id).andExpect(jsonPath("$.intentos").value(1))
                .andExpect(jsonPath("$.puedeEnviar").value(false));
        verify(correo).send(argThat((SimpleMailMessage mensaje) ->
                CORREO_TRABAJADOR.equals(mensaje.getTo()[0])
                        && mensaje.getText().contains("22.86 kg/m²")
                        && mensaje.getText().contains("NORMAL")));
    }

    @Test
    void conservaElEstadoDeUnCorreoEnviadoAntesDelCambio() throws Exception {
        long id = registrarImc();
        jdbc.update("""
                INSERT INTO notificacion_correo (id_trabajador, tipo_evaluacion, id_imc, destinatario,
                    asunto, estado_envio, intentos, fecha_envio)
                VALUES (?, 'IMC', ?, ?, 'Resultado de evaluación de IMC', 'ENVIADO', 1, UTC_TIMESTAMP(6))
                """, trabajador, id, CORREO_TRABAJADOR);

        confirmarEnvio(id).andExpect(jsonPath("$.estado").value("ENVIADO"))
                .andExpect(jsonPath("$.puedeEnviar").value(false));
        verifyNoInteractions(correo);
    }

    @Test
    void listaEvaluacionesRecientesConLimiteYOrden() throws Exception {
        // La consulta es global y la base de pruebas puede contener datos de ejemplo.
        LocalDateTime ultima = jdbc.queryForObject(
                "SELECT MAX(fecha_evaluacion) FROM evaluacion_imc", LocalDateTime.class);
        LocalDateTime inicio = ultima == null ? LocalDateTime.of(2026, 1, 1, 12, 0)
                : ultima.withNano(0).plusMinutes(1);

        // Insertar en orden inverso permite detectar si se ordena solo por ID.
        for (int i = 20; i >= 0; i--) {
            jdbc.update("""
                    INSERT INTO evaluacion_imc
                        (id_trabajador, id_usuario, fecha_evaluacion, peso_kg, talla_m, imc, clasificacion)
                    VALUES (?, ?, ?, 70, 1.75, 22.86, 'NORMAL')
                    """, trabajador, medico, inicio.plusMinutes(i));
        }

        ResultActions recientes = ejecutar(get("/api/evaluaciones-imc/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20))
                .andExpect(jsonPath("$[0].trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$[0].trabajador.tipoDocumento").value("DNI"))
                .andExpect(jsonPath("$[0].trabajador.nroDocumento").value(DOCUMENTO));
        for (int i = 0; i < 20; i++) {
            String fecha = inicio.plusMinutes(20 - i).toInstant(ZoneOffset.UTC).toString();
            recientes.andExpect(jsonPath("$[" + i + "].fechaEvaluacion").value(fecha));
        }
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

    private long registrarImc() throws Exception {
        ejecutar(post("/api/evaluaciones-imc").contentType(APPLICATION_JSON)
                .content(solicitud(trabajador, medico, "70", "1.75"))).andExpect(status().isCreated());
        return jdbc.queryForObject("SELECT id_imc FROM evaluacion_imc WHERE id_trabajador = ?", Long.class, trabajador);
    }

    private ResultActions confirmarEnvio(long id) throws Exception {
        return ejecutar(post("/api/evaluaciones-imc/{id}/notificacion", id).contentType(APPLICATION_JSON)
                .content("""
                        {"destinatario":"%s"}
                        """.formatted(CORREO_TRABAJADOR))).andExpect(status().isOk());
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
