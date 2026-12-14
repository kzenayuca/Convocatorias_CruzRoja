package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.shared.application.*;

class ServiceMaintenanceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 10, 12, 0);
    private final UUID calloutId = UUID.randomUUID();
    private final UUID volunteer = UUID.randomUUID();
    private final UUID enrollment = UUID.randomUUID();
    private final MaintenanceRepository repository = mock(MaintenanceRepository.class);
    private final CalloutWorkflow workflow = mock(CalloutWorkflow.class);
    private final MonthlyLedger ledger = mock(MonthlyLedger.class);
    private final ExecutionContext context = mock(ExecutionContext.class);
    private final NotificationPublisher notifications = mock(NotificationPublisher.class);
    private final ServiceMaintenance maintenance =
            new ServiceMaintenance(repository, workflow, ledger, context, notifications);

    @BeforeEach
    void clock() {
        when(context.now()).thenReturn(NOW);
    }

    @Test
    void closedMonthSkipsAllServiceMutationsButStillPreparesPreviousMonth() {
        var callout = endedService();
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        when(ledger.closed(CalloutFixture.from(callout))).thenReturn(true);
        maintenance.runMaintenance();
        verifyNoInteractions(workflow);
        verify(repository, never()).pendingEnrollments(any());
        verify(repository, never()).markUnattended(any());
        verify(repository).prepareReport(YearMonth.of(2029, 12));
    }

    @Test
    void incompleteServiceAtDeadlineIsCancelledBeforeExpiringEnrollments() {
        var callout = endedService();
        callout.put("status", "ABIERTA");
        callout.remove("opened_at");
        callout.put("deadline", NOW);
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        maintenance.runMaintenance();
        var order = inOrder(workflow);
        order.verify(workflow).synchronize(CalloutFixture.from(callout));
        order.verify(workflow).complete(CalloutFixture.from(callout));
        order.verify(workflow)
                .cancel(eq(CalloutFixture.from(callout)), contains("puestos obligatorios"));
        verify(repository, never()).pendingEnrollments(any());
    }

    @Test
    void endedServiceCreatesAbsenceBeforeMarkingUnattendedAndClosingAttendance() {
        var callout = endedService();
        var attendance = new HashMap<String, Object>();
        attendance.put("id", enrollment);
        attendance.put("volunteer_id", volunteer);
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        when(repository.accepted(calloutId))
                .thenReturn(List.of(Map.of("id", enrollment, "volunteer_id", volunteer)));
        when(repository.lockPendingAttendance(calloutId)).thenReturn(List.of(attendance));
        maintenance.runMaintenance();
        var order = inOrder(repository);
        order.verify(repository).ensureAbsence(enrollment, volunteer, calloutId, volunteer);
        order.verify(repository).markUnattended(calloutId);
        order.verify(repository).autoConfirm(enrollment, false, 0);
        verify(notifications)
                .publish(eq(volunteer), eq("ASISTENCIA"), contains("0.0 h."), anyString());
    }

    @Test
    void attendanceIsNotAutoConfirmedBeforeSevenDays() {
        var callout = endedService();
        callout.put("end_at", NOW.minusDays(7).plusSeconds(1));
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        maintenance.runMaintenance();
        verify(repository).markUnattended(calloutId);
        verify(repository, never()).lockPendingAttendance(any());
    }

    @Test
    void pendingRequestsExpireAtStartEvenIfServiceIsCancelled() {
        var callout = endedService();
        callout.put("status", "CANCELADA");
        callout.put("start_at", NOW);
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        when(repository.pendingEnrollments(calloutId))
                .thenReturn(List.of(Map.of("id", enrollment, "volunteer_id", volunteer)));
        maintenance.runMaintenance();
        verify(repository).expire(enrollment, NOW);
        verify(notifications)
                .publish(eq(volunteer), eq("INSCRIPCION"), contains("rechazada"), anyString());
        verify(repository, never()).markUnattended(any());
    }

    @Test
    void pendingRequestsArePreservedBeforeTheStart() {
        var callout = endedService();
        callout.put("status", "CANCELADA");
        callout.put("start_at", NOW.plusSeconds(1));
        when(repository.lockDue(NOW)).thenReturn(List.of(CalloutFixture.from(callout)));
        when(repository.pendingEnrollments(calloutId))
                .thenReturn(List.of(Map.of("id", enrollment, "volunteer_id", volunteer)));

        maintenance.runMaintenance();

        verify(repository, never()).expire(any(), any());
        verifyNoInteractions(notifications);
    }

    @Test
    void newlyPreparedReportNotifiesChiefs() {
        var month = YearMonth.of(2029, 12);
        when(repository.prepareReport(month)).thenReturn(true);
        when(repository.chiefs()).thenReturn(List.of(volunteer));
        maintenance.runMaintenance();
        verify(notifications)
                .publish(
                        eq(volunteer),
                        eq("REPORTE"),
                        contains(month.toString()),
                        eq("/reports?month=" + month));
    }

    private Map<String, Object> endedService() {
        return new HashMap<>(
                Map.of(
                        "id",
                        calloutId,
                        "status",
                        "FINALIZADA",
                        "kind",
                        "SERVICIO",
                        "title",
                        "Servicio de prueba",
                        "opened_at",
                        NOW.minusDays(8),
                        "start_at",
                        NOW.minusDays(8),
                        "end_at",
                        NOW.minusDays(7)));
    }
}
