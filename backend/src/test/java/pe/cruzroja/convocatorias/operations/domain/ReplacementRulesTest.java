package pe.cruzroja.convocatorias.operations.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReplacementRulesTest {
    final LocalDateTime start = LocalDateTime.of(2030, 1, 5, 8, 0);
    final UUID user = UUID.randomUUID(), replacement = UUID.randomUUID();

    @Test
    void requestIncludesFullNameAndSustainingReason() {
        var requestedAt = start.minusDays(3);
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.submit("", "Ana Torres", start, requestedAt));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.submit("Motivo", " ", start, requestedAt));
        assertDoesNotThrow(
                () ->
                        ReplacementRequest.submit(
                                "Motivo documentado", "Ana Torres", start, start.minusDays(3)));
    }

    @Test
    void exact48HoursAreAllowedButNotOneSecondLater() {
        var tooLate = start.minusHours(48).plusSeconds(1);
        assertDoesNotThrow(
                () ->
                        ReplacementRequest.submit(
                                "Motivo", "Ana Torres", start, start.minusHours(48)));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.submit("Motivo", "Ana Torres", start, tooLate));
    }

    @Test
    void approvalAlwaysNeedsAnotherPersonAndVerifiedRequirements() {
        var approvedAt = start.minusDays(1);
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.approve(user, null, true, start, approvedAt));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.approve(user, user, true, start, approvedAt));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.approve(user, replacement, false, start, approvedAt));
        assertDoesNotThrow(
                () ->
                        ReplacementRequest.approve(
                                user, replacement, true, start, start.minusSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReplacementRequest.approve(user, replacement, true, start, start));
    }
}
