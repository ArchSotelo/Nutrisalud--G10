package pe.edu.cibertec.nutrisalud.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.edu.cibertec.nutrisalud.security.UsuarioAutenticado;

import java.math.BigDecimal;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
class SaltoVerticalMySqlTest {
    private static final String RUC = "00000000997";
    private static final String CORREO_MEDICO = "medico.hu07@example.test";
    private static final String DOCUMENTO = "00129007";
    private static final String CORREO_TRABAJADOR = "ana.hu07@example.test";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private JavaMailSender correo;
    private Long trabajador;
    private Long medico;

    @BeforeEach
    void preparar() {
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa HU07', ?)", RUC);
        Long empresa = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, RUC);
        jdbc.update("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Ana', 'Prueba', 'ana.hu07@example.test')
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
            jdbc.update("DELETE FROM evaluacion_salto_vertical WHERE id_trabajador = ?", trabajador);
            jdbc.update("DELETE FROM trabajador WHERE id_trabajador = ?", trabajador);
        }
        if (medico != null) {
            jdbc.update("DELETE FROM usuario WHERE id_usuario = ?", medico);
        }
        jdbc.update("DELETE FROM empresa WHERE ruc = ?", RUC);
    }

    @Test
    void listaLasVeintePruebasMasRecientes() throws Exception {
        for (int i = 0; i < 22; i++) {
            jdbc.update("""
                    INSERT INTO evaluacion_salto_vertical
                        (id_trabajador, id_usuario, fecha_evaluacion, masa_kg, alcance_pie_cm,
                         alcance_salto_cm, altura_salto_cm, indicador_rendimiento)
                    VALUES (?, ?, DATE_ADD('2099-01-01 00:00:00', INTERVAL ? SECOND), 70, 200, 240, 40, 3544)
                    """, trabajador, medico, i);
        }
        ejecutar(get("/api/evaluaciones-salto-vertical/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20))
                .andExpect(jsonPath("$[0].trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$[0].trabajador.tipoDocumento").value("DNI"))
                .andExpect(jsonPath("$[0].trabajador.nroDocumento").value(DOCUMENTO))
                .andExpect(jsonPath("$[0].fechaEvaluacion").value("2099-01-01T00:00:21Z"))
                .andExpect(jsonPath("$[19].fechaEvaluacion").value("2099-01-01T00:00:02Z"));
    }

    @Test
    void guardaLasMedidasAsociadasConElTrabajador() throws Exception {
        ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "70", "200", "240")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idSalto").isNumber())
                .andExpect(jsonPath("$.idTrabajador").value(trabajador))
                .andExpect(jsonPath("$.idUsuario").value(medico))
                .andExpect(jsonPath("$.fechaEvaluacion").isString())
                .andExpect(jsonPath("$.alturaSaltoCm").value(40.0))
                .andExpect(jsonPath("$.unidadAlturaSalto").value("cm"))
                .andExpect(jsonPath("$.indicadorRendimiento").value(3544.0))
                .andExpect(jsonPath("$.unidadIndicadorRendimiento").value("W"));

        assertEquals(new BigDecimal("3544.00"), jdbc.queryForObject("""
                SELECT indicador_rendimiento FROM evaluacion_salto_vertical
                WHERE id_trabajador = ? AND id_usuario = ?
                """, BigDecimal.class, trabajador, medico));
    }

    @Test
    void enviaLosResultadosSoloAlConfirmarYNoDuplicaElCorreo() throws Exception {
        habilitarCorreo();
        long id = registrarSalto();
        ejecutar(get("/api/evaluaciones-salto-vertical/{id}/notificacion", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.destinatario").value(CORREO_TRABAJADOR));
        verifyNoInteractions(correo);

        confirmarCorreo(id, CORREO_TRABAJADOR).andExpect(jsonPath("$.estado").value("ENVIADO"));
        confirmarCorreo(id, CORREO_TRABAJADOR).andExpect(jsonPath("$.puedeEnviar").value(false));

        var mensaje = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correo).send(mensaje.capture());
        assertEquals(CORREO_TRABAJADOR, mensaje.getValue().getTo()[0]);
        assertTrue(mensaje.getValue().getText().contains("Altura del salto: 40.00 cm"));
        assertTrue(mensaje.getValue().getText().contains("Potencia pico estimada: 3544.00 W"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT intentos FROM notificacion_correo WHERE id_salto = ?", Integer.class, id));
    }

    @Test
    void rechazaElEnvioSiNoHayAutorizacionOVerificacion() throws Exception {
        long id = registrarSalto();
        confirmarCorreo(id, CORREO_TRABAJADOR)
                .andExpect(jsonPath("$.estado").value("OMITIDO"))
                .andExpect(jsonPath("$.puedeEnviar").value(false));

        jdbc.update("UPDATE trabajador SET envio_autorizado = TRUE WHERE id_trabajador = ?", trabajador);
        confirmarCorreo(id, CORREO_TRABAJADOR)
                .andExpect(jsonPath("$.mensaje").value("El correo del trabajador está pendiente de verificación."));
        verifyNoInteractions(correo);
    }

    @Test
    void pideConfirmarDeNuevoSiCambioElCorreo() throws Exception {
        habilitarCorreo();
        long id = registrarSalto();
        jdbc.update("UPDATE trabajador SET correo = ? WHERE id_trabajador = ?", "nuevo@example.test", trabajador);

        confirmarCorreo(id, CORREO_TRABAJADOR)
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.destinatario").value("nuevo@example.test"))
                .andExpect(jsonPath("$.mensaje").value("El correo del trabajador cambió. Revisa el nuevo destinatario y vuelve a confirmar."));
        verifyNoInteractions(correo);
    }

    @Test
    void informaElFalloDeEnvioYConservaLaEvaluacion() throws Exception {
        habilitarCorreo();
        long id = registrarSalto();
        doThrow(new MailSendException("Fallo simulado del servicio SMTP")).when(correo).send(any(SimpleMailMessage.class));

        confirmarCorreo(id, CORREO_TRABAJADOR)
                .andExpect(jsonPath("$.estado").value("POR_VERIFICAR"))
                .andExpect(jsonPath("$.puedeEnviar").value(false));
        confirmarCorreo(id, CORREO_TRABAJADOR).andExpect(jsonPath("$.estado").value("POR_VERIFICAR"));
        ejecutar(get("/api/evaluaciones-salto-vertical/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alturaSaltoCm").value(40.0));
        verify(correo).send(any(SimpleMailMessage.class));
    }

    @ParameterizedTest
    @CsvSource({
            "null, 200, 240", "70, null, 240", "70, 200, null", "29.99, 200, 240",
            "70, 0, 240", "70, 200, 350.01", "70, 200, 240.001",
            "70, 200, 200", "30, 200, 201"
    })
    void rechazaMedidasInvalidas(String masa, String pie, String salto) throws Exception {
        ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, masa, pie, salto)))
                .andExpect(status().isBadRequest());
        verificarSinSaltos();
    }

    @Test
    void rechazaTrabajadorInexistenteOMedicoInactivo() throws Exception {
        ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                        .content(solicitud(Long.MAX_VALUE, medico, "70", "200", "240")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Trabajador no encontrado"));

        jdbc.update("UPDATE usuario SET estado = FALSE WHERE id_usuario = ?", medico);
        ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "70", "200", "240")))
                .andExpect(status().isNotFound());
        verificarSinSaltos();
    }

    @Test
    void consultaUnaEvaluacionGuardadaConSusUnidades() throws Exception {
        jdbc.update("""
                INSERT INTO evaluacion_salto_vertical
                    (id_trabajador, id_usuario, masa_kg, alcance_pie_cm, alcance_salto_cm,
                     altura_salto_cm, indicador_rendimiento, observaciones)
                VALUES (?, ?, 70, 200, 240, 40, 3544, 'Prueba registrada')
                """, trabajador, medico);
        Long id = jdbc.queryForObject(
                "SELECT id_salto FROM evaluacion_salto_vertical WHERE id_trabajador = ?", Long.class, trabajador);

        ejecutar(get("/api/evaluaciones-salto-vertical/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idSalto").value(id))
                .andExpect(jsonPath("$.idTrabajador").value(trabajador))
                .andExpect(jsonPath("$.idUsuario").value(medico))
                .andExpect(jsonPath("$.fechaEvaluacion").isString())
                .andExpect(jsonPath("$.masaKg").value(70.0))
                .andExpect(jsonPath("$.alcancePieCm").value(200.0))
                .andExpect(jsonPath("$.alcanceSaltoCm").value(240.0))
                .andExpect(jsonPath("$.alturaSaltoCm").value(40.0))
                .andExpect(jsonPath("$.unidadAlturaSalto").value("cm"))
                .andExpect(jsonPath("$.indicadorRendimiento").value(3544.0))
                .andExpect(jsonPath("$.unidadIndicadorRendimiento").value("W"))
                .andExpect(jsonPath("$.observaciones").value("Prueba registrada"));
    }

    @Test
    void recuperaLaPruebaRecienGuardadaConLaMismaFechaYResultados() throws Exception {
        var registrada = ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                        .content(solicitud(trabajador, medico, "70", "200", "240")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idSalto").isNumber())
                .andExpect(jsonPath("$.fechaEvaluacion").isString())
                .andExpect(jsonPath("$.trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$.trabajador.apellidos").value("Prueba"))
                .andReturn().getResponse();

        var resultado = json.readTree(registrada.getContentAsByteArray());
        ejecutar(get("/api/evaluaciones-salto-vertical/{id}", resultado.path("idSalto").asLong()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTrabajador").value(trabajador))
                .andExpect(jsonPath("$.trabajador.nombres").value("Ana"))
                .andExpect(jsonPath("$.trabajador.apellidos").value("Prueba"))
                .andExpect(jsonPath("$.fechaEvaluacion").value(resultado.path("fechaEvaluacion").asText()))
                .andExpect(jsonPath("$.alturaSaltoCm").value(40.0))
                .andExpect(jsonPath("$.unidadAlturaSalto").value("cm"))
                .andExpect(jsonPath("$.indicadorRendimiento").value(3544.0))
                .andExpect(jsonPath("$.unidadIndicadorRendimiento").value("W"));
    }

    @Test
    void devuelve404SiNoExisteLaEvaluacion() throws Exception {
        ejecutar(get("/api/evaluaciones-salto-vertical/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail")
                        .value("No existe una evaluación de salto vertical con ID " + Long.MAX_VALUE));
    }

    @Test
    void listaSoloLosSaltosDelTrabajadorDeMasRecienteAMasAntiguo() throws Exception {
        jdbc.update("""
                INSERT INTO evaluacion_salto_vertical
                    (id_trabajador, id_usuario, fecha_evaluacion, masa_kg, alcance_pie_cm,
                     alcance_salto_cm, altura_salto_cm, indicador_rendimiento)
                VALUES (?, ?, '2025-01-06 10:00:00', 70, 200, 240, 40, 3544),
                       (?, ?, '2025-01-05 10:00:00', 70, 200, 250, 50, 4151),
                       (?, ?, '2025-01-06 10:00:00', 70, 200, 245, 45, 3847.50)
                """, trabajador, medico, trabajador, medico, trabajador, medico);

        Long empresa = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, RUC);
        String documentoOtro = "00129008";
        jdbc.update("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Otro', 'Trabajador', 'otro.salto@example.test')
                """, empresa, documentoOtro);
        Long otro = jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE id_empresa = ? AND nro_documento = ?",
                Long.class, empresa, documentoOtro);
        try {
            ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                    .content(solicitud(otro, medico, "70", "200", "255"))).andExpect(status().isCreated());

            ejecutar(get("/api/evaluaciones-salto-vertical/trabajador/{idTrabajador}", trabajador))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].idTrabajador").value(trabajador))
                    .andExpect(jsonPath("$[0].alturaSaltoCm").value(45.0))
                    .andExpect(jsonPath("$[0].unidadAlturaSalto").value("cm"))
                    .andExpect(jsonPath("$[0].indicadorRendimiento").value(3847.50))
                    .andExpect(jsonPath("$[0].unidadIndicadorRendimiento").value("W"))
                    .andExpect(jsonPath("$[1].alturaSaltoCm").value(40.0))
                    .andExpect(jsonPath("$[2].alturaSaltoCm").value(50.0));
        } finally {
            jdbc.update("DELETE FROM evaluacion_salto_vertical WHERE id_trabajador = ?", otro);
            jdbc.update("DELETE FROM trabajador WHERE id_trabajador = ?", otro);
        }
    }

    @Test
    void devuelveHistorialVacioSiElTrabajadorNoTieneSaltos() throws Exception {
        ejecutar(get("/api/evaluaciones-salto-vertical/trabajador/{idTrabajador}", trabajador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void devuelve404SiElTrabajadorDelHistorialNoExiste() throws Exception {
        ejecutar(get("/api/evaluaciones-salto-vertical/trabajador/{idTrabajador}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Trabajador no encontrado"));
    }

    private void verificarSinSaltos() {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM evaluacion_salto_vertical WHERE id_trabajador = ?",
                Integer.class, trabajador));
    }

    private void habilitarCorreo() {
        jdbc.update("""
                UPDATE trabajador SET correo_verificado = TRUE, envio_autorizado = TRUE
                WHERE id_trabajador = ?
                """, trabajador);
    }

    private long registrarSalto() throws Exception {
        var respuesta = ejecutar(post("/api/evaluaciones-salto-vertical").contentType(APPLICATION_JSON)
                .content(solicitud(trabajador, medico, "70", "200", "240")))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(respuesta.getContentAsByteArray()).path("idSalto").asLong();
    }

    private ResultActions confirmarCorreo(long id, String destinatario) throws Exception {
        return ejecutar(post("/api/evaluaciones-salto-vertical/{id}/notificacion", id).contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("destinatario", destinatario).toString()))
                .andExpect(status().isOk());
    }

    private String solicitud(Long idTrabajador, Long idUsuario, String masa, String pie, String salto) {
        return """
                {
                  "idTrabajador": %d, "idUsuario": %d,
                  "masaKg": %s, "alcancePieCm": %s, "alcanceSaltoCm": %s
                }
                """.formatted(idTrabajador, idUsuario, masa, pie, salto);
    }

    private ResultActions ejecutar(MockHttpServletRequestBuilder peticion) throws Exception {
        var usuario = new UsuarioAutenticado(medico, "medico-prueba", CORREO_MEDICO, "prueba", "MEDICO", true);
        return mvc.perform(peticion.with(user(usuario)).with(csrfEnEncabezado()));
    }
}
