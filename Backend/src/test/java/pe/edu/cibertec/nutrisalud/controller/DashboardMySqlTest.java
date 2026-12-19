package pe.edu.cibertec.nutrisalud.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}"
})
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "MEDICO")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*/nutrisalud_v4_test(\\?.*)?")
class DashboardMySqlTest {
    private static final String DIA = "2026-12-01";
    // En consultas globales, el médico creado en cada prueba identifica sus propias evaluaciones.
    private static final String EVALUACIONES_PRUEBA = "$.evaluaciones[?(@.idUsuario == %d)]";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    private Long empresa;
    private Long primera;
    private Long segundo;
    private Long externo;
    private Long medico;

    @BeforeEach
    void preparar() {
        empresa = crearEmpresa("00000000911");
        Long otraEmpresa = crearEmpresa("00000000912");
        primera = crearTrabajador(empresa, "12340911");
        segundo = crearTrabajador(empresa, "12340912");
        externo = crearTrabajador(otraEmpresa, "12340913");
        jdbc.update("""
                INSERT INTO usuario (nombres, apellidos, correo, contrasena_hash, rol)
                VALUES ('Médico', 'Prueba', 'dashboard.qa@example.test', 'prueba', 'MEDICO')
                """);
        medico = jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE correo = 'dashboard.qa@example.test'", Long.class);
    }

    @Test
    void agrupaImcPorEmpresaEIncluyeTodoElDiaEnLima() throws Exception {
        guardarImc(primera, "2026-12-01 04:59:59", 72, 18, "BAJO_PESO");
        guardarImc(primera, "2026-12-01 05:00:00", 88, 22, "NORMAL");
        guardarImc(segundo, "2026-12-01 18:00:00", 100, 25, "SOBREPESO");
        guardarImc(primera, "2026-12-02 04:59:59.999999", 80, 20, "NORMAL");
        guardarImc(primera, "2026-12-02 05:00:00", 120, 30, "OBESIDAD");
        guardarImc(externo, "2026-12-01 18:00:00", 120, 30, "OBESIDAD");

        mvc.perform(consulta("IMC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvaluaciones").value(3))
                .andExpect(jsonPath("$.totalTrabajadores").value(2))
                .andExpect(jsonPath("$.promedioUltimoResultado").value(22.50))
                .andExpect(jsonPath("$.evaluaciones[*].imc").value(contains(20.0, 25.0, 22.0)));
    }

    @Test
    void resumeLosUltimosSaltosYDevuelveLasUnidades() throws Exception {
        guardarSalto(primera, "2026-12-01 05:00:00", 40, 3544);
        guardarSalto(primera, "2026-12-01 18:00:00", 50, 4151);
        guardarSalto(segundo, "2026-12-01 17:00:00", 30, 2937);
        guardarSalto(externo, "2026-12-01 18:00:00", 50, 4151);

        mvc.perform(consulta("SALTO_VERTICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvaluaciones").value(3))
                .andExpect(jsonPath("$.totalTrabajadores").value(2))
                .andExpect(jsonPath("$.promedioUltimoResultado").value(40.0))
                .andExpect(jsonPath("$.evaluaciones[*].alturaSaltoCm").value(contains(50.0, 30.0, 40.0)))
                .andExpect(jsonPath("$.evaluaciones[0].unidadAlturaSalto").value("cm"))
                .andExpect(jsonPath("$.evaluaciones[0].unidadIndicadorRendimiento").value("W"));
    }

    @Test
    void devuelveCerosYListaVaciaSiNoHayEvaluaciones() throws Exception {
        mvc.perform(consulta("IMC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvaluaciones").value(0))
                .andExpect(jsonPath("$.totalTrabajadores").value(0))
                .andExpect(jsonPath("$.promedioUltimoResultado").doesNotExist())
                .andExpect(jsonPath("$.evaluaciones").isEmpty());
    }

    @Test
    void rechazaEmpresaInexistenteYFechasInvertidas() throws Exception {
        mvc.perform(get("/api/dashboard/evaluaciones")
                        .param("idEmpresa", Long.toString(Long.MAX_VALUE)).param("tipo", "IMC")
                        .param("desde", DIA).param("hasta", DIA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/dashboard/evaluaciones")
                        .param("idEmpresa", empresa.toString()).param("tipo", "IMC")
                        .param("desde", "2026-12-02").param("hasta", DIA))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/dashboard/evaluaciones").param("idTrabajador", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void filtraPorEmpresaTrabajadorOTipoSinExigirOtrosCriterios() throws Exception {
        guardarImc(primera, "2026-12-01 05:00:00.000100", 88, 22, "NORMAL");
        guardarSalto(primera, "2026-12-01 05:00:00.000200", 40, 3544);
        guardarImc(segundo, "2026-12-02 05:00:00", 100, 25, "SOBREPESO");
        guardarSalto(externo, "2026-12-01 05:00:00", 50, 4151);

        mvc.perform(get("/api/dashboard/evaluaciones").param("idEmpresa", empresa.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("AMBAS"))
                .andExpect(jsonPath("$.totalEvaluaciones").value(3))
                .andExpect(jsonPath("$.totalTrabajadores").value(2))
                .andExpect(jsonPath("$.evaluaciones[*].idTrabajador")
                        .value(contains(segundo.intValue(), primera.intValue(), primera.intValue())))
                .andExpect(jsonPath("$.evaluaciones[1].alturaSaltoCm").value(40.0))
                .andExpect(jsonPath("$.evaluaciones[2].imc").value(22.0));

        mvc.perform(get("/api/dashboard/evaluaciones").param("idTrabajador", primera.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTrabajador").value(primera))
                .andExpect(jsonPath("$.totalEvaluaciones").value(2))
                .andExpect(jsonPath("$.evaluaciones[0].alturaSaltoCm").value(40.0))
                .andExpect(jsonPath("$.evaluaciones[1].imc").value(22.0));

        mvc.perform(get("/api/dashboard/evaluaciones").param("tipo", "SALTO_VERTICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("SALTO_VERTICAL"))
                .andExpect(jsonPath("$.evaluaciones[*].imc").isEmpty())
                .andExpect(jsonPath(EVALUACIONES_PRUEBA + ".idTrabajador", medico)
                        .value(contains(primera.intValue(), externo.intValue())))
                .andExpect(jsonPath(EVALUACIONES_PRUEBA + ".alturaSaltoCm", medico)
                        .value(contains(40.0, 50.0)));
    }

    @Test
    void filtraPorFechaConLimitesOpcionalesEnHoraDeLima() throws Exception {
        guardarImc(primera, "2026-12-01 04:59:59.999999", 88, 22, "NORMAL");
        guardarSalto(externo, "2026-12-01 05:00:00", 40, 3544);
        guardarImc(segundo, "2026-12-02 05:00:00", 100, 25, "SOBREPESO");

        mvc.perform(get("/api/dashboard/evaluaciones").param("desde", DIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath(EVALUACIONES_PRUEBA + ".idTrabajador", medico)
                        .value(contains(segundo.intValue(), externo.intValue())));
        mvc.perform(get("/api/dashboard/evaluaciones").param("hasta", DIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath(EVALUACIONES_PRUEBA + ".idTrabajador", medico)
                        .value(contains(externo.intValue(), primera.intValue())));
    }

    @Test
    void combinaTodosLosFiltrosYDevuelveVacioSiNoCoinciden() throws Exception {
        guardarImc(primera, "2026-12-01 06:00:00", 88, 22, "NORMAL");
        guardarSalto(primera, "2026-12-01 05:00:00", 40, 3544);
        guardarSalto(primera, "2026-12-02 05:00:00", 50, 4151);
        guardarSalto(segundo, "2026-12-01 18:00:00", 30, 2937);
        guardarSalto(externo, "2026-12-01 19:00:00", 50, 4151);

        mvc.perform(consulta("SALTO_VERTICAL").param("idTrabajador", primera.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluaciones[*].alturaSaltoCm").value(contains(40.0)));
        mvc.perform(consulta("SALTO_VERTICAL").param("idTrabajador", externo.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvaluaciones").value(0))
                .andExpect(jsonPath("$.evaluaciones").isEmpty());
    }

    @Test
    void restringeElDashboardAlMedico() throws Exception {
        mvc.perform(consulta("IMC").with(anonymous())).andExpect(status().isUnauthorized());
        mvc.perform(consulta("IMC").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder consulta(String tipo) {
        return get("/api/dashboard/evaluaciones").param("idEmpresa", empresa.toString())
                .param("tipo", tipo).param("desde", DIA).param("hasta", DIA);
    }

    private Long crearEmpresa(String ruc) {
        jdbc.update("INSERT INTO empresa (razon_social, ruc) VALUES ('Empresa Dashboard', ?)", ruc);
        return jdbc.queryForObject("SELECT id_empresa FROM empresa WHERE ruc = ?", Long.class, ruc);
    }

    private Long crearTrabajador(Long empresa, String dni) {
        jdbc.update("""
                INSERT INTO trabajador (id_empresa, nro_documento, nombres, apellidos, correo)
                VALUES (?, ?, 'Persona', 'Prueba', 'persona@example.test')
                """, empresa, dni);
        return jdbc.queryForObject("SELECT id_trabajador FROM trabajador WHERE nro_documento = ?", Long.class, dni);
    }

    private void guardarImc(Long trabajador, String fecha, int peso, int imc, String clasificacion) {
        jdbc.update("""
                INSERT INTO evaluacion_imc
                    (id_trabajador, id_usuario, fecha_evaluacion, peso_kg, talla_m, imc, clasificacion)
                VALUES (?, ?, ?, ?, 2.00, ?, ?)
                """, trabajador, medico, fecha, peso, imc, clasificacion);
    }

    private void guardarSalto(Long trabajador, String fecha, int altura, int potencia) {
        jdbc.update("""
                INSERT INTO evaluacion_salto_vertical
                    (id_trabajador, id_usuario, fecha_evaluacion, masa_kg, alcance_pie_cm,
                     alcance_salto_cm, altura_salto_cm, indicador_rendimiento)
                VALUES (?, ?, ?, 70, 200, ?, ?, ?)
                """, trabajador, medico, fecha, 200 + altura, altura, potencia);
    }
}
