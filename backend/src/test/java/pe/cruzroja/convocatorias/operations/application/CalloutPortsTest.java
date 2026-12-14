package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.*;

class CalloutPortsTest {
    @Test
    void workflowLocksAndSynchronizesThroughIndependentCapabilities() {
        var reads = mock(CalloutReadRepository.class);
        var commands = mock(CalloutCommandRepository.class);
        var eligibility = mock(CalloutEligibilityRepository.class);
        var responsible = mock(CalloutResponsibleRepository.class);
        var enrollments = mock(EnrollmentRepository.class);
        var context = mock(ExecutionContext.class);
        var notifications = mock(NotificationPublisher.class);
        var workflow =
                new CalloutWorkflow(
                        reads,
                        commands,
                        eligibility,
                        responsible,
                        enrollments,
                        context,
                        notifications);
        var id = UUID.randomUUID();
        var start = LocalDateTime.of(2030, 1, 5, 8, 0);
        var c =
                CalloutFixture.from(
                        Map.of(
                                "id",
                                id,
                                "kind",
                                "SERVICIO",
                                "status",
                                "ABIERTA",
                                "start_at",
                                start,
                                "end_at",
                                start.plusHours(3),
                                "deadline",
                                start.minusDays(1),
                                "total_volunteers",
                                1));
        when(reads.snapshot(id, true)).thenReturn(c);
        when(eligibility.members(id))
                .thenReturn(List.of(new Callout.Member(UUID.randomUUID(), "SOCORRISTA", false)));
        assertSame(c, workflow.locked(id));
        workflow.synchronize(c);
        verify(commands).status(id, CalloutStatus.CERRADA);
        verifyNoInteractions(responsible);
    }

    @Test
    void legacyNullTotalIsComputedFromSlotsAndResponsibleWithoutMutatingProjection() {
        var eligibility = mock(CalloutEligibilityRepository.class);
        var workflow =
                new CalloutWorkflow(
                        mock(CalloutReadRepository.class),
                        mock(CalloutCommandRepository.class),
                        eligibility,
                        mock(CalloutResponsibleRepository.class),
                        mock(EnrollmentRepository.class),
                        mock(ExecutionContext.class),
                        mock(NotificationPublisher.class));
        var id = UUID.randomUUID();
        var c =
                CalloutFixture.from(
                        Map.of(
                                "id",
                                id,
                                "socorrista_slots",
                                2,
                                "graduate_slots",
                                1,
                                "trainee_slots",
                                1,
                                "radio_slots",
                                1,
                                "pilot_slots",
                                1));
        when(eligibility.members(id))
                .thenReturn(List.of(new Callout.Member(UUID.randomUUID(), "RESPONSABLE", true)));
        assertEquals(7, workflow.total(c));
        assertNull(c.totalVolunteers());
    }
}
