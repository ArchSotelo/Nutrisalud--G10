package pe.edu.cibertec.nutrisalud.controller;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pe.edu.cibertec.nutrisalud.entity.Trabajador;
import pe.edu.cibertec.nutrisalud.repository.TrabajadorRepository;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
class TrabajadorMySqlTest {
    private static final String RUC_PRUEBA = "00000000991";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TrabajadorRepository trabajadores;
    private Long empresaId;

    @BeforeEach
    void crearEmpresa() {
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES (?, ?)", "Empresa HU01", RUC_PRUEBA);
        empresaId = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, RUC_PRUEBA);
    }

    @AfterEach
    void eliminarDatosDeLaPrueba() {
        if (empresaId != null) {
            jdbc.update("DELETE FROM trabajador WHERE id_empresa = ?", empresaId);
            jdbc.update("DELETE FROM empresa WHERE id_empresa = ?", empresaId);
        }
    }

    @Test
    void medicoVerificaYAutorizaSoloElCorreoActual() throws Exception {
        Long id = crearTrabajador("01234567");
        String correo = "{\"correo\":\"ana@example.test\"}";
        String autorizar = "{\"correo\":\"ana@example.test\",\"autorizado\":true}";
        mvc.perform(put("/api/trabajadores/{id}/correo/autorizacion", id).with(user("medico").roles("MEDICO"))
                .with(csrfEnEncabezado()).contentType(APPLICATION_JSON).content(autorizar)).andExpect(status().isConflict());
        mvc.perform(post("/api/trabajadores/{id}/correo/verificacion", id).with(user("medico").roles("MEDICO"))
                .with(csrfEnEncabezado()).contentType(APPLICATION_JSON).content(correo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correoVerificado").value(true));
        mvc.perform(put("/api/trabajadores/{id}/correo/autorizacion", id).with(user("medico").roles("MEDICO"))
                .with(csrfEnEncabezado()).contentType(APPLICATION_JSON).content(autorizar))
                .andExpect(status().isOk()).andExpect(jsonPath("$.envioAutorizado").value(true));
        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                .content(solicitud(empresaId, "DNI", "\"01234567\"", "nuevo@example.test")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correoVerificado").value(false))
                .andExpect(jsonPath("$.envioAutorizado").value(false));
        ejecutar(post("/api/trabajadores/{id}/correo/verificacion", id).contentType(APPLICATION_JSON).content(correo))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/trabajadores/{id}/correo/verificacion", id).with(csrfEnEncabezado())
                .contentType(APPLICATION_JSON).content(correo)).andExpect(status().isUnauthorized());
    }

    @Test
    void registraYRecuperaEnOtraTransaccion() throws Exception {
        ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idTrabajador").isNumber())
                .andExpect(jsonPath("$.nroDocumento").value("01234567"))
                .andExpect(jsonPath("$.estado").value(true))
                .andExpect(jsonPath("$.correoVerificado").value(false))
                .andExpect(jsonPath("$.envioAutorizado").value(false));

        Long id = jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE id_empresa = ?",
                Long.class, empresaId);
        Trabajador guardado = trabajadores.findById(id).orElseThrow();
        assertEquals("01234567", guardado.getNroDocumento());
        assertEquals("ana@example.test", guardado.getCorreo());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"1234567", "123456789", "0123456a", "１２３４５６７８"})
    void rechazaDniInvalido(String dni) throws Exception {
        String documento = dni == null ? "null" : "\"" + dni + "\"";
        ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", documento, "ana@example.test")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("nroDocumento"));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void rechazaSolicitudSinCamposObligatorios() throws Exception {
        ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.length()").value(6));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void rechazaTipoDeDocumentoNumerico() throws Exception {
        String cuerpo = solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")
                .replace("\"DNI\"", "0");
        assertEquals(400, registrar(cuerpo));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void rechazaCorreoInvalido() throws Exception {
        ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"01234567\"", "correo-invalido")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("correo"));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void rechazaEmpresaInexistente() throws Exception {
        assertEquals(404, registrar(solicitud(Long.MAX_VALUE, "DNI", "\"01234567\"", "ana@example.test")));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void rechazaRegistrarConEmpresaInactiva() throws Exception {
        jdbc.update("UPDATE empresa SET estado = false WHERE id_empresa = ?", empresaId);

        ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Selecciona una empresa activa para asignar al trabajador."));
        assertEquals(0, cantidadRegistrada());
    }

    @Test
    void permiteElMismoNumeroConDistintoTipo() throws Exception {
        assertEquals(201, registrar(solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")));
        assertEquals(409, registrar(solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")));
        assertEquals(201, registrar(solicitud(empresaId, "CE", "\"01234567\"", "ana@example.test")));
        assertEquals(2, cantidadRegistrada());
    }

    @Test
    void registraUnaSolaFilaConSolicitudesConcurrentes() throws Exception {
        String cuerpo = solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test");
        CountDownLatch inicio = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primera = ejecutor.submit(() -> {
                inicio.await();
                return registrar(cuerpo);
            });
            var segunda = ejecutor.submit(() -> {
                inicio.await();
                return registrar(cuerpo);
            });
            inicio.countDown();
            var estados = List.of(primera.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), estados.stream().sorted().toList());
        }
        assertEquals(1, cantidadRegistrada());
    }

    @Test
    void listaConsultaYActualizaElTrabajador() throws Exception {
        Long id = crearTrabajador("01234567");
        jdbc.update("UPDATE trabajador SET correo_verificado = TRUE, envio_autorizado = TRUE "
                + "WHERE id_trabajador = ?", id);
        ejecutar(get("/api/trabajadores")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idTrabajador == %s)].nroDocumento", id)
                        .value(contains("01234567")));

        String edicion = solicitud(empresaId, "DNI", "\"01234567\"", "nuevo@example.test");
        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON).content(edicion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTrabajador").value(id))
                .andExpect(jsonPath("$.correoVerificado").value(false))
                .andExpect(jsonPath("$.envioAutorizado").value(false));

        ejecutar(get("/api/trabajadores/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("nuevo@example.test"));
    }

    @Test
    void conservaLaEmpresaActualInactivaYSoloPermiteCambiarAUnaActiva() throws Exception {
        Long id = crearTrabajador("01234567");
        jdbc.update("UPDATE empresa SET estado = false WHERE id_empresa = ?", empresaId);
        String rucDestino = "00000000935";
        jdbc.update("INSERT INTO empresa (razon_social, ruc, estado) VALUES ('Empresa destino', ?, false)", rucDestino);
        Long destino = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, rucDestino);
        try {
            ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                            .content(solicitud(empresaId, "DNI", "\"01234567\"", "nuevo@example.test")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.idEmpresa").value(empresaId))
                    .andExpect(jsonPath("$.correo").value("nuevo@example.test"));

            String cambio = solicitud(destino, "DNI", "\"01234567\"", "nuevo@example.test");
            ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON).content(cambio))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Selecciona una empresa activa para asignar al trabajador."));
            ejecutar(get("/api/trabajadores/{id}", id))
                    .andExpect(jsonPath("$.idEmpresa").value(empresaId));

            jdbc.update("UPDATE empresa SET estado = true WHERE id_empresa = ?", destino);
            ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON).content(cambio))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.idEmpresa").value(destino));
        } finally {
            jdbc.update("DELETE FROM trabajador WHERE id_trabajador = ?", id);
            jdbc.update("DELETE FROM empresa WHERE id_empresa = ?", destino);
        }
    }

    @Test
    void editarRespetaValidacionYDocumentoUnico() throws Exception {
        Long id = crearTrabajador("01234567");
        crearTrabajador("01234568");

        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"01234568\"", "ana@example.test")))
                .andExpect(status().isConflict());
        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"123\"", "ana@example.test")))
                .andExpect(status().isBadRequest());
        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                        .content(solicitud(Long.MAX_VALUE, "DNI", "\"01234567\"", "ana@example.test")))
                .andExpect(status().isNotFound());
        assertEquals("01234567", trabajadores.findById(id).orElseThrow().getNroDocumento());
    }

    @Test
    void eliminaTrabajadorSinReferenciasYDevuelve404EnOperacionesPosteriores() throws Exception {
        Long id = crearTrabajador("01234567");

        ejecutar(delete("/api/trabajadores/{id}", id)).andExpect(status().isNoContent());
        assertFalse(trabajadores.existsById(id));
        ejecutar(delete("/api/trabajadores/{id}", id)).andExpect(status().isNotFound());
        ejecutar(get("/api/trabajadores/{id}", id)).andExpect(status().isNotFound());
        ejecutar(put("/api/trabajadores/{id}", id).contentType(APPLICATION_JSON)
                        .content(solicitud(empresaId, "DNI", "\"01234567\"", "ana@example.test")))
                .andExpect(status().isNotFound());
    }

    @Test
    void conservaTrabajadorConEvaluacionAsociada() throws Exception {
        Long id = crearTrabajador("01234567");
        String correoMedico = "evaluacion.hu01@example.test";
        jdbc.update("""
                INSERT INTO usuario (nombres, apellidos, correo, contrasena_hash, rol)
                VALUES ('Médico', 'Prueba', ?, 'prueba', 'MEDICO')
                """, correoMedico);
        Long medico = jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE correo = ?", Long.class, correoMedico);
        try {
            jdbc.update("""
                    INSERT INTO evaluacion_imc (id_trabajador, id_usuario, peso_kg, talla_m, imc, clasificacion)
                    VALUES (?, ?, 70, 1.75, 22.86, 'NORMAL')
                    """, id, medico);
            ejecutar(delete("/api/trabajadores/{id}", id)).andExpect(status().isConflict());
            assertTrue(trabajadores.existsById(id));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM evaluacion_imc WHERE id_trabajador = ?", Integer.class, id));
        } finally {
            jdbc.update("DELETE FROM notificacion_correo WHERE id_trabajador = ?", id);
            jdbc.update("DELETE FROM evaluacion_imc WHERE id_trabajador = ?", id);
            jdbc.update("DELETE FROM usuario WHERE id_usuario = ?", medico);
        }
    }

    @Test
    void buscaDocumentoExactoConCerosInicialesEnDistintosTipos() throws Exception {
        Long id = crearTrabajador("01234567");
        crearTrabajador("01234568");
        assertEquals(201, registrar(solicitud(empresaId, "CE", "\"01234567\"", "ana@example.test")));

        ejecutar(get("/api/trabajadores/buscar").param("nroDocumento", "01234567"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(2))
                .andExpect(jsonPath("$.trabajadores[0].idTrabajador").value(id))
                .andExpect(jsonPath("$.trabajadores[0].tipoDocumento").value("DNI"))
                .andExpect(jsonPath("$.trabajadores[1].tipoDocumento").value("CE"))
                .andExpect(jsonPath("$.mensaje").doesNotExist());
    }

    @Test
    void devuelveMensajeSiLaBusquedaNoTieneCoincidencias() throws Exception {
        crearTrabajador("01234567");

        ejecutar(get("/api/trabajadores/buscar").param("nroDocumento", "0123456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(0))
                .andExpect(jsonPath("$.mensaje").value("No se encontraron trabajadores con ese documento"));
    }

    @Test
    void rechazaBusquedaSinDocumentoValido() throws Exception {
        ejecutar(get("/api/trabajadores/buscar")).andExpect(status().isBadRequest());
        ejecutar(get("/api/trabajadores/buscar").param("nroDocumento", "  "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void buscaParteDelApellidoSinDistinguirMayusculasNiTildes() throws Exception {
        Long id = crearTrabajador("01234567");
        crearTrabajador("01234568");
        jdbc.update("UPDATE trabajador SET apellidos = ? WHERE id_trabajador = ?", "Pérez García", id);

        ejecutar(get("/api/trabajadores/buscar").param("apellido", "  GARCIA  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(1))
                .andExpect(jsonPath("$.trabajadores[0].idTrabajador").value(id))
                .andExpect(jsonPath("$.mensaje").doesNotExist());
    }

    @Test
    void buscaElApellidoLiteralYDevuelveMensajeSiNoCoincide() throws Exception {
        crearTrabajador("01234567");

        ejecutar(get("/api/trabajadores/buscar").param("apellido", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(0))
                .andExpect(jsonPath("$.mensaje").value("No se encontraron trabajadores con ese apellido"));
    }

    @Test
    void rechazaApellidoVacioODosCriterios() throws Exception {
        ejecutar(get("/api/trabajadores/buscar").param("apellido", "  "))
                .andExpect(status().isBadRequest());
        ejecutar(get("/api/trabajadores/buscar").param("apellido", "Torres").param("nroDocumento", "01234567"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void paginaSugerenciasDeApellidoEnUnDirectorioConMasDeMilTrabajadores() throws Exception {
        List<Object[]> datos = IntStream.range(0, 1025)
                .mapToObj(indice -> new Object[]{empresaId, "07%06d".formatted(indice)})
                .toList();
        jdbc.batchUpdate("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Ana', 'García Paginada', 'paginacion@example.test')
                """, datos);

        mvc.perform(get("/api/trabajadores/sugerencias").param("termino", "garcia paginada")
                        .with(user("medico").roles("MEDICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(52))
                .andExpect(jsonPath("$.totalTrabajadores").value(1025))
                .andExpect(jsonPath("$.trabajadores.length()").value(20))
                .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("07000000"))
                .andExpect(jsonPath("$.trabajadores[0].empresa").value("Empresa HU01"))
                .andExpect(jsonPath("$.trabajadores[0].correo").doesNotExist())
                .andExpect(jsonPath("$.trabajadores[19].nroDocumento").value("07000019"));

        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "garcia paginada").param("pagina", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("07000020"));
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "garcia paginada").param("pagina", "52"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(5))
                .andExpect(jsonPath("$.trabajadores[4].nroDocumento").value("07001024"));
    }

    @Test
    void sugierePorInicioDelDocumentoConCerosInicialesOLetras() throws Exception {
        crearTrabajador("01234567");
        assertEquals(201, registrar(solicitud(empresaId, "PASAPORTE", "\"AB12345\"", "pasaporte@example.test")));
        assertEquals(201, registrar(solicitud(empresaId, "PASAPORTE", "\"AB\"", "corto@example.test")));

        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "0123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(1))
                .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("01234567"));
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "ab1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores[0].tipoDocumento").value("PASAPORTE"))
                .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("AB12345"));
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "ab"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores.length()").value(1))
                .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("AB"));
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "sin coincidencias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabajadores").isEmpty());
    }

    @Test
    void limitaLasSugerenciasYElConteoALaEmpresaParaAmbasClasesDeBusqueda() throws Exception {
        String rucOtraEmpresa = "00000000992";
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa externa', ?)", rucOtraEmpresa);
        Long otraEmpresa = jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, rucOtraEmpresa);
        try {
            jdbc.batchUpdate("""
                    INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                    VALUES (?, ?, 'Ana', 'García', 'filtro@example.test')
                    """, List.of(new Object[]{empresaId, "01234567"}, new Object[]{otraEmpresa, "01234568"}));

            for (String termino : List.of("0123456", "garcia")) {
                ejecutar(get("/api/trabajadores/sugerencias").param("termino", termino)
                                .param("idEmpresa", empresaId.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalTrabajadores").value(1))
                        .andExpect(jsonPath("$.totalPaginas").value(1))
                        .andExpect(jsonPath("$.trabajadores.length()").value(1))
                        .andExpect(jsonPath("$.trabajadores[0].nroDocumento").value("01234567"))
                        .andExpect(jsonPath("$.trabajadores[0].idEmpresa").value(empresaId));
            }
            ejecutar(get("/api/trabajadores/sugerencias").param("termino", "gar%"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.trabajadores").isEmpty());
            ejecutar(get("/api/trabajadores/sugerencias").param("termino", "garcia"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalTrabajadores").value(2));
        } finally {
            jdbc.update("DELETE FROM trabajador WHERE id_empresa = ?", otraEmpresa);
            jdbc.update("DELETE FROM empresa WHERE id_empresa = ?", otraEmpresa);
        }
    }

    @Test
    void rechazaSugerenciasSinTerminoValidoOSinPaginaPositiva() throws Exception {
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "    "))
                .andExpect(status().isBadRequest());
        ejecutar(get("/api/trabajadores/sugerencias").param("termino", "torres").param("pagina", "0"))
                .andExpect(status().isBadRequest());
    }

    private Long crearTrabajador(String documento) throws Exception {
        assertEquals(201, registrar(solicitud(empresaId, "DNI", "\"" + documento + "\"", "ana@example.test")));
        return jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE id_empresa = ? AND nro_documento = ?",
                Long.class, empresaId, documento);
    }

    private int registrar(String cuerpo) throws Exception {
        return ejecutar(post("/api/trabajadores").contentType(APPLICATION_JSON).content(cuerpo))
                .andReturn().getResponse().getStatus();
    }

    private int cantidadRegistrada() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM trabajador WHERE id_empresa = ?", Integer.class, empresaId);
    }

    private String solicitud(Long idEmpresa, String tipo, String documento, String correo) {
        return """
                {
                  "idEmpresa": %s,
                  "tipoDocumento": "%s",
                  "nroDocumento": %s,
                  "nombres": "Ana",
                  "apellidos": "Torres",
                  "correo": "%s"
                }
                """.formatted(idEmpresa, tipo, documento, correo);
    }

    private ResultActions ejecutar(MockHttpServletRequestBuilder peticion) throws Exception {
        return mvc.perform(peticion.with(user("admin").roles("ADMIN")).with(csrfEnEncabezado()));
    }
}
