package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

class CalloutPlanningTest {
    private final CalloutRepository repository = mock(CalloutRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final CalloutWorkflow workflow = mock(CalloutWorkflow.class);
    private final ExecutionContext context = mock(ExecutionContext.class);
    private final NotificationPublisher notifications = mock(NotificationPublisher.class);
    private final UUID chief = UUID.randomUUID();
    private final LocalDateTime now = LocalDateTime.of(2030, 1, 1, 8, 0);
    private CalloutPlanning planning;

    @BeforeEach
    void setup() {
        when(context.actor()).thenReturn(new Actor(chief, "JEFATURA", false));
        when(context.now()).thenReturn(now);
        planning =
                new CalloutPlanning(
                        new ServicesUseCases.Ports(
                                repository, repository, repository, repository, repository),
                        enrollments,
                        workflow,
                        new UseCaseEnvironment(context, notifications));
    }

    @Test
    void volunteerCannotCreateOrReadCodeHistory() {
        when(context.actor()).thenReturn(new Actor(UUID.randomUUID(), "VOLUNTARIO", false));
        var request = request();
        assertThrows(AccessDenied.class, () -> planning.create(request));
        assertThrows(AccessDenied.class, planning::codes);
        verifyNoInteractions(repository, enrollments, workflow, notifications);
    }

    @Test
    void creationKeepsReservationRetryAndAuditOrder() {
        when(repository.nextCodeSequence("I", 2030)).thenReturn(1, 2);
        when(repository.codeReserved("I-ENE-2030-001")).thenReturn(true);
        var request = request();
        var id = planning.create(request).get("id");
        assertNotNull(id);
        var order = inOrder(repository);
        order.verify(repository).nextCodeSequence("I", 2030);
        order.verify(repository).codeReserved("I-ENE-2030-001");
        order.verify(repository).nextCodeSequence("I", 2030);
        order.verify(repository).codeReserved("I-ENE-2030-002");
        order.verify(repository).create(id, request, chief, "I-ENE-2030-002");
        order.verify(repository).generatedCode(id, new ServiceCode("I", now, 2));
        order.verify(repository).recordCode(id, "I-ENE-2030-002", "Guardia", chief);
    }

    @Test
    void publishingChecksPermissionAndNotifiesOnlyCompatibleVolunteers() {
        var id = UUID.randomUUID();
        var eligible = UUID.randomUUID();
        var ineligible = UUID.randomUUID();
        var draft =
                CalloutFixture.from(
                        Map.of(
                                "id",
                                id,
                                "title",
                                "Guardia",
                                "status",
                                "BORRADOR",
                                "start_at",
                                now.plusDays(5),
                                "deadline",
                                now.plusDays(4),
                                "service_code",
                                "I-ENE-2030-001"));
        when(workflow.locked(id)).thenReturn(draft);
        when(repository.activeUsers()).thenReturn(List.of(eligible, ineligible));
        when(workflow.compatible(draft, eligible)).thenReturn(true);

        planning.status(id, new ServicesUseCases.Status(CalloutStatus.ABIERTA));

        var order = inOrder(workflow, repository, notifications);
        order.verify(workflow).locked(id);
        order.verify(workflow).editPermission(draft);
        order.verify(repository).status(id, CalloutStatus.ABIERTA);
        order.verify(workflow).locked(id);
        order.verify(workflow).synchronize(draft);
        order.verify(repository).activeUsers();
        order.verify(workflow).compatible(draft, eligible);
        order.verify(notifications)
                .publish(
                        eligible, "CONVOCATORIA", "Nueva convocatoria: Guardia", "/callouts/" + id);
        order.verify(workflow).compatible(draft, ineligible);
        verifyNoMoreInteractions(notifications);
    }

    private ServicesUseCases.Callout request() {
        var start = now.plusDays(5);
        return new ServicesUseCases.Callout(
                "Guardia",
                "Apoyo comunitario",
                new ServiceWindow(start, start.plusHours(3), start.minusDays(1)),
                "Arequipa",
                "Curso afín",
                new TeamCapacity(2, 0, 0, 0),
                "SERVICIO",
                "Salud",
                null,
                "Guardia",
                "I");
    }
}
