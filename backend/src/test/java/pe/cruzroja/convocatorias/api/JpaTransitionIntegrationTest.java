package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.cruzroja.convocatorias.membership.infrastructure.JpaVolunteerRepository;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.ServiceWindow;
import pe.cruzroja.convocatorias.operations.domain.TeamCapacity;
import pe.cruzroja.convocatorias.operations.infrastructure.JpaCalloutRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JpaEnrollmentRepository;

/**
 * DA-06: durante la transición, las escrituras JPA deben ser visibles al SQL heredado, revertirse
 * junto con él y respetar los bloqueos de fila en ambos sentidos. Sin {@code @Transactional} de
 * clase: cada caso controla su propia transacción.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@ActiveProfiles("local-demo")
@SpringBootTest(
        properties = {
            "spring.datasource.url=${TEST_DB_URL}",
            "spring.datasource.username=${TEST_DB_USER:convocatorias}",
            "spring.datasource.password=${TEST_DB_PASSWORD:convocatorias}"
        })
class JpaTransitionIntegrationTest {
    private static final UUID CHIEF = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID VOLUNTEER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final LocalDateTime START = LocalDateTime.of(2040, 3, 1, 9, 0);

    @Autowired JpaCalloutRepository callouts;
    @Autowired JpaEnrollmentRepository enrollments;
    @Autowired JpaVolunteerRepository volunteers;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate sql;

    private final ExecutorService other = Executors.newSingleThreadExecutor();
    private UUID committedCallout;

    @AfterEach
    void cleanUp() {
        other.shutdownNow();
        if (committedCallout != null) {
            sql.update("DELETE FROM enrollments WHERE callout_id=?", committedCallout);
            sql.update("DELETE FROM callouts WHERE id=?", committedCallout);
        }
    }

    // ---- Visibilidad de escrituras ----

    @Test
    void ormWritesAreVisibleToLegacySqlReadsInTheSameTransaction() {
        inRolledBackTransaction(
                () -> {
                    UUID callout = draft();
                    assertEquals("BORRADOR", callouts.snapshot(callout, false).status());
                    callouts.status(callout, CalloutStatus.ABIERTA);
                    assertEquals("ABIERTA", callouts.snapshot(callout, false).status());

                    enrollments.save(
                            null, VOLUNTEER, callout, "SOCORRISTA", null, null, START.minusDays(1));
                    assertEquals(1, enrollments.byUser(callout, VOLUNTEER, false).size());

                    volunteers.phone(VOLUNTEER, "999888777");
                    assertEquals("999888777", volunteers.profile(VOLUNTEER).phone());
                });
    }

    @Test
    void legacySqlWriteBeforeAnOrmCommandIsNotOverwritten() {
        inRolledBackTransaction(
                () -> {
                    UUID callout = draft();
                    callouts.snapshot(callout, false);
                    callouts.synchronizeResponsible(callout, null, VOLUNTEER, CHIEF, START);

                    callouts.status(callout, CalloutStatus.ABIERTA);

                    assertEquals(
                            VOLUNTEER,
                            sql.queryForObject(
                                    "SELECT responsible_id FROM callouts WHERE id=?",
                                    UUID.class,
                                    callout));
                });
    }

    // ---- Rollback ----

    @Test
    void rollbackRevertsOrmAndLegacySqlWritesTogether() {
        UUID callout = UUID.randomUUID();
        inRolledBackTransaction(
                () -> {
                    create(callout);
                    enrollments.save(
                            null, VOLUNTEER, callout, "SOCORRISTA", null, null, START.minusDays(1));
                    callouts.synchronizeResponsible(callout, null, VOLUNTEER, CHIEF, START);
                    assertEquals(1, count("callouts", "id", callout));
                    assertEquals(1, count("responsible_history", "callout_id", callout));
                });

        assertEquals(0, count("callouts", "id", callout));
        assertEquals(0, count("enrollments", "callout_id", callout));
        assertEquals(0, count("responsible_history", "callout_id", callout));
    }

    // ---- Bloqueos ----

    @Test
    void legacySqlRowLockBlocksOrmWriterUntilTheHolderFinishes() {
        UUID enrollment = committedEnrollment();
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            enrollments.find(enrollment, true); // SELECT ... FOR UPDATE heredado
                            assertThrows(
                                    DataAccessException.class,
                                    () ->
                                            inOtherTransaction(
                                                    () -> enrollments.cancelReplaced(enrollment)));
                        });

        inOtherTransaction(() -> enrollments.cancelReplaced(enrollment));
        assertEquals("CANCELADA", enrollments.find(enrollment, false).get("status"));
    }

    @Test
    void ormRowLockBlocksLegacySqlLockUntilTheHolderRollsBack() {
        UUID enrollment = committedEnrollment();
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            enrollments.cancelReplaced(enrollment); // bloqueo JPA + flush
                            assertThrows(
                                    DataAccessException.class,
                                    () ->
                                            inOtherTransaction(
                                                    () -> enrollments.find(enrollment, true)));
                            status.setRollbackOnly();
                        });

        inOtherTransaction(() -> enrollments.find(enrollment, true));
        assertEquals("CONFIRMADA", enrollments.find(enrollment, false).get("status"));
    }

    // ---- Apoyo ----

    private UUID committedEnrollment() {
        committedCallout = UUID.randomUUID();
        var template = new TransactionTemplate(transactions);
        template.executeWithoutResult(
                status -> {
                    create(committedCallout);
                    enrollments.save(
                            null,
                            VOLUNTEER,
                            committedCallout,
                            "SOCORRISTA",
                            null,
                            null,
                            START.minusDays(1));
                });
        return (UUID) enrollments.byUser(committedCallout, VOLUNTEER, false).get(0).get("id");
    }

    private void inRolledBackTransaction(Runnable work) {
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            work.run();
                            status.setRollbackOnly();
                        });
    }

    /** Segunda transacción en otro hilo; falla rápido si la fila está bloqueada. */
    private void inOtherTransaction(Runnable work) {
        var future =
                other.submit(
                        () ->
                                new TransactionTemplate(transactions)
                                        .executeWithoutResult(
                                                status -> {
                                                    sql.execute("SET LOCAL lock_timeout = '300ms'");
                                                    work.run();
                                                }));
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException(failure.getCause());
        } catch (InterruptedException | java.util.concurrent.TimeoutException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private int count(String table, String column, UUID id) {
        return sql.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE " + column + "=?", Integer.class, id);
    }

    private UUID draft() {
        UUID id = UUID.randomUUID();
        create(id);
        return id;
    }

    private void create(UUID id) {
        var request =
                new ServicesUseCases.Callout(
                        "Transición JPA/JDBC",
                        "Fixture aislado",
                        new ServiceWindow(START, START.plusHours(3), START.minusDays(1)),
                        "Arequipa",
                        "Uniforme",
                        new TeamCapacity(2, 0, 0, 0),
                        "SERVICIO",
                        "Voluntariado",
                        null,
                        "Apoyo",
                        "I");
        callouts.create(id, request, CHIEF, "TRN-" + id);
    }
}
