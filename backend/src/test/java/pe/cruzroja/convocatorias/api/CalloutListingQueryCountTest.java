package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.membership.infrastructure.JdbcVolunteerEligibility;
import pe.cruzroja.convocatorias.operations.application.CalloutPresentation;
import pe.cruzroja.convocatorias.operations.application.CalloutServicePorts;
import pe.cruzroja.convocatorias.operations.application.CalloutWorkflow;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases;
import pe.cruzroja.convocatorias.operations.infrastructure.JdbcCalloutRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JdbcEnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.Actor;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.UseCaseEnvironment;

/** DA-07: mide sentencias SQL por página con distintos tamaños de historial en PostgreSQL. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@ActiveProfiles("local-demo")
@SpringBootTest(
        properties = {
            "spring.datasource.url=${TEST_DB_URL}",
            "spring.datasource.username=${TEST_DB_USER:convocatorias}",
            "spring.datasource.password=${TEST_DB_PASSWORD:convocatorias}"
        })
@Transactional
class CalloutListingQueryCountTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2041, 6, 15, 12, 0);
    private static final int MAX_QUERIES_PER_PAGE = 7;

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate sql;

    @ParameterizedTest
    @ValueSource(ints = {5, 60})
    void queriesPerPageDoNotGrowWithHistory(int history) {
        String tag = "DA07-" + UUID.randomUUID();
        UUID chief = user("JEFATURA", tag);
        UUID volunteer = user("VOLUNTARIO", tag);
        for (int i = 1; i <= history; i++) {
            UUID callout = callout(tag, NOW.minusDays(i), "FINALIZADA");
            if (i % 3 == 0) attended(callout, volunteer, chief, NOW.minusDays(i));
        }
        callout(tag, NOW.plusDays(2), "ABIERTA");
        callout(tag, NOW.plusDays(3), "BORRADOR");

        var counting = new CountingJdbcTemplate(dataSource);
        var chiefPage =
                useCases(counting, new Actor(chief, "JEFATURA", false)).callouts(search(tag));
        int chiefQueries = counting.reset();
        var ownPage =
                useCases(counting, new Actor(volunteer, "VOLUNTARIO", false)).callouts(search(tag));
        int volunteerQueries = counting.reset();

        assertEquals(history, chiefPage.totalItems());
        assertEquals(Math.min(20, history), chiefPage.items().size());
        assertEquals(history / 3, ownPage.totalItems());
        assertTrue(chiefQueries <= MAX_QUERIES_PER_PAGE, "jefatura: " + chiefQueries);
        assertTrue(volunteerQueries <= MAX_QUERIES_PER_PAGE, "voluntario: " + volunteerQueries);
    }

    private static ServicesUseCases.CalloutSearch search(String tag) {
        return new ServicesUseCases.CalloutSearch(true, tag, Set.of(), 0, 20);
    }

    private static ServicesUseCases useCases(JdbcTemplate db, Actor actor) {
        ExecutionContext context =
                new ExecutionContext() {
                    @Override
                    public Actor actor() {
                        return actor;
                    }

                    @Override
                    public LocalDateTime now() {
                        return NOW;
                    }
                };
        var repository = new JdbcCalloutRepository(db, new JdbcVolunteerEligibility(db));
        var enrollments = new JdbcEnrollmentRepository(db);
        var workflow = new CalloutWorkflow(repository, enrollments, context, null);
        var presentation = new CalloutPresentation(repository, enrollments, workflow, context);
        return new ServicesUseCases(
                new CalloutServicePorts(repository, repository, repository, repository, repository),
                enrollments,
                workflow,
                null,
                new ServicesUseCases.Collaborators(null, null, presentation, null),
                new UseCaseEnvironment(context, null));
    }

    private UUID user(String role, String tag) {
        UUID id = UUID.randomUUID();
        sql.update(
                "INSERT INTO users(id,name,email,password_hash,role,graduated,status) VALUES (?,?,?,?,?,false,'ACTIVO')",
                id,
                tag,
                id + "@da07.test",
                "x",
                role);
        sql.update(
                "INSERT INTO volunteer_profiles(user_id,document) VALUES (?,?)",
                id,
                id.toString().substring(0, 8));
        return id;
    }

    private UUID callout(String tag, LocalDateTime start, String status) {
        UUID id = UUID.randomUUID();
        sql.update(
                "INSERT INTO callouts(id,title,start_at,end_at,deadline,capacity,minimum_participants,status,kind,service_type,location,total_volunteers,socorrista_slots) VALUES (?,?,?,?,?,4,4,?,'SERVICIO','Apoyo Salud','Arequipa',4,4)",
                id,
                tag,
                start,
                start.plusHours(4),
                start.minusDays(1),
                status);
        return id;
    }

    private void attended(UUID callout, UUID volunteer, UUID responsible, LocalDateTime at) {
        UUID enrollment = UUID.randomUUID();
        sql.update(
                "INSERT INTO enrollments(id,volunteer_id,callout_id,status,position) VALUES (?,?,?,'CONFIRMADA','SOCORRISTA')",
                enrollment,
                volunteer,
                callout);
        sql.update(
                "INSERT INTO attendance_records(id,enrollment_id,volunteer_id,callout_id,responsible_id,status,check_in) VALUES (?,?,?,?,?,'PRESENTE',?)",
                UUID.randomUUID(),
                enrollment,
                volunteer,
                callout,
                responsible,
                at);
    }

    /**
     * Cuenta cada lectura pública que usan los repositorios. Cada sobrecarga delega en métodos
     * internos distintos, por lo que una sentencia se cuenta una sola vez.
     */
    private static final class CountingJdbcTemplate extends JdbcTemplate {
        private int statements;

        CountingJdbcTemplate(DataSource dataSource) {
            super(dataSource);
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            statements++;
            return super.queryForList(sql, args);
        }

        @Override
        public <T> List<T> queryForList(String sql, Class<T> type, Object... args) {
            statements++;
            return super.queryForList(sql, type, args);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> type, Object... args) {
            statements++;
            return super.queryForObject(sql, type, args);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            statements++;
            return super.query(sql, mapper, args);
        }

        @Override
        public void query(String sql, RowCallbackHandler handler, Object... args) {
            statements++;
            super.query(sql, handler, args);
        }

        int reset() {
            int counted = statements;
            statements = 0;
            return counted;
        }
    }
}
