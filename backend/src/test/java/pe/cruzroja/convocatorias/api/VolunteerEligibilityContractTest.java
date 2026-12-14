package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.operations.application.CalloutRepository;
import pe.cruzroja.convocatorias.shared.application.NotFound;
import pe.cruzroja.convocatorias.shared.application.VolunteerEligibility;
import pe.cruzroja.convocatorias.shared.application.VolunteerEligibility.Enablement;

/**
 * DA-01: Membresía responde la elegibilidad con sus tablas y Operaciones la consume solo mediante
 * el contrato. Cada prueba revierte sus datos al terminar.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@ActiveProfiles("local-demo")
@SpringBootTest(
        properties = {
            "spring.datasource.url=${TEST_DB_URL}",
            "spring.datasource.username=${TEST_DB_USER:convocatorias}",
            "spring.datasource.password=${TEST_DB_PASSWORD:convocatorias}"
        })
@Transactional
class VolunteerEligibilityContractTest {
    private static final UUID CHIEF = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final LocalDateTime AT = LocalDateTime.of(2040, 3, 1, 9, 0);

    @Autowired VolunteerEligibility eligibility;
    @Autowired CalloutRepository callouts;
    @Autowired JdbcTemplate sql;

    @Test
    void graduatedVolunteerIsEnabledOnlyInYearsWithAnAnnualCycle() {
        UUID user = account("VOLUNTARIO", true, "ACTIVO");
        cycle(user, 2040);
        assertEquals(
                Map.of(2040, true, 2041, false),
                eligibility.annualEligibility(user, List.of(2040, 2041)));
        var enablement = eligibility.enablement(user);
        assertEquals(new Enablement(true, false, Set.of(2040)), enablement);
        assertTrue(enablement.enabled(2040));
        assertFalse(enablement.enabled(2041));
    }

    @Test
    void volunteerInTrainingIsEnabledEveryYearWithoutCycles() {
        UUID user = account("VOLUNTARIO", false, "ACTIVO");
        assertEquals(
                Map.of(2040, true, 2041, true),
                eligibility.annualEligibility(user, List.of(2040, 2041)));
        assertTrue(eligibility.enablement(user).everyYear());
        assertTrue(eligibility.enablement(user).enabled(2099));
    }

    @Test
    void standingReflectsAccountAndQualificationsAndInactiveAccountsAreNotEnabled() {
        UUID user = account("VOLUNTARIO", true, "INACTIVO");
        sql.update(
                "UPDATE volunteer_profiles SET radio_qualified=true,pilot_qualified=false WHERE user_id=?",
                user);
        assertEquals(
                new VolunteerEligibility.Standing(false, true, true, true, false),
                eligibility.standing(user));
        assertFalse(eligibility.enablement(user).activeVolunteer());
        assertFalse(eligibility.activeAccounts().contains(user));
        UUID activeVolunteer = account("VOLUNTARIO", false, "ACTIVO");
        assertTrue(eligibility.activeAccounts().contains(activeVolunteer));
    }

    @Test
    void unknownAccountHasNoStandingAndNoEnablement() {
        UUID unknown = UUID.randomUUID();
        assertThrows(NotFound.class, () -> eligibility.standing(unknown));
        assertEquals(Enablement.NONE, eligibility.enablement(unknown));
        assertTrue(eligibility.annualEligibility(unknown, List.of(2040)).isEmpty());
        assertThrows(NotFound.class, () -> callouts.annualEligible(unknown, 2040));
    }

    @Test
    void operationsReadsEligibilityThroughTheMembershipContract() {
        UUID user = account("VOLUNTARIO", true, "ACTIVO");
        cycle(user, 2040);
        var participant = callouts.participant(user);
        assertTrue(participant.active());
        assertTrue(participant.graduated());
        assertTrue(callouts.annualEligible(user, 2040));
        assertFalse(callouts.annualEligible(user, 2041));
        assertEquals(
                eligibility.annualEligibility(user, List.of(2040, 2041)),
                callouts.annualEligibility(user, List.of(2040, 2041)));
        assertEquals(Set.copyOf(eligibility.activeAccounts()), Set.copyOf(callouts.activeUsers()));
    }

    private UUID account(String role, boolean graduated, String status) {
        UUID id = UUID.randomUUID();
        sql.update(
                "INSERT INTO users(id,name,email,password_hash,role,graduated,status) SELECT ?,'Elegibilidad DA-01',?,password_hash,?,?,? FROM users WHERE id=?",
                id,
                "da01-" + id + "@test.invalid",
                role,
                graduated,
                status,
                CHIEF);
        sql.update(
                "INSERT INTO volunteer_profiles(user_id,document) VALUES (?,?)",
                id,
                "E-" + id.toString().substring(0, 12));
        return id;
    }

    private void cycle(UUID user, int year) {
        sql.update(
                "INSERT INTO annual_enrollments(user_id,year,registered_by,registered_at,source) VALUES (?,?,?,?,'INSCRIPCION')",
                user,
                year,
                CHIEF,
                AT);
    }
}
