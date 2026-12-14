package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.*;

class CalloutPresentationTest {
    private final UUID user = UUID.randomUUID();
    private final UUID calloutId = UUID.randomUUID();
    private final UUID responsible = UUID.randomUUID();
    private final CalloutRepository repository = mock(CalloutRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final CalloutWorkflow workflow = mock(CalloutWorkflow.class);
    private final ExecutionContext context = mock(ExecutionContext.class);
    private final CalloutPresentation presentation =
            new CalloutPresentation(repository, enrollments, workflow, context);

    @BeforeEach
    void actor() {
        when(context.actor()).thenReturn(new Actor(user, "VOLUNTARIO", false));
        when(workflow.reading(any())).thenReturn(workflow);
    }

    @ParameterizedTest
    @CsvSource({
        "CANCELADA,true,true,CANCELADO",
        "FINALIZADA,false,false,FINALIZADO",
        "ABIERTA,true,true,FINALIZADO",
        "ABIERTA,true,false,EN CURSO",
        "ABIERTA,false,false,PROGRAMADO"
    })
    void executionStateKeepsItsPrecedence(
            String status, boolean opened, boolean closed, String expected) {
        var callout = callout(status);
        if (opened) callout.put("opened_at", LocalDateTime.of(2030, 1, 1, 8, 0));
        if (closed) callout.put("closed_at", LocalDateTime.of(2030, 1, 1, 9, 0));
        assertSame(callout, presentation.present(callout));
        assertEquals(expected, callout.get("execution"));
        assertNull(callout.get("my_enrollment"));
        assertEquals("Consultar a jefatura", callout.get("contact"));
    }

    @Test
    void unconfirmedVolunteerCannotReadResponsiblePhone() {
        var callout = callout("ABIERTA");
        callout.put("responsible_id", responsible);
        presentation.present(callout);
        verify(repository, never()).responsiblePhone(any(), any());
        verify(repository, never()).responsiblePhones(anyCollection());
    }

    @Test
    void confirmedVolunteerCanSeeContactAndOwnEnrollment() {
        var callout = callout("ABIERTA");
        callout.put("responsible_id", responsible);
        var enrollment =
                Map.<String, Object>of(
                        "id", user, "status", "CONFIRMADA", "position", "SOCORRISTA");
        when(enrollments.byUserInCallouts(List.of(calloutId), user))
                .thenReturn(Map.of(calloutId, List.of(enrollment)));
        when(repository.responsiblePhones(List.of(calloutId)))
                .thenReturn(Map.of(calloutId, "900000001"));
        presentation.present(callout);
        assertEquals("900000001", callout.get("contact"));
        assertEquals(enrollment, callout.get("my_enrollment"));
    }

    @Test
    void eligiblePositionsExcludeResponsibleTrainingAndUnneededGraduate() {
        var callout = callout("ABIERTA");
        when(workflow.qualified(callout, user, "SOCORRISTA")).thenReturn(true);
        presentation.present(callout);
        assertEquals(List.of("SOCORRISTA"), callout.get("eligible_positions"));
        verify(workflow, never()).qualified(callout, user, "RESPONSABLE");
        verify(workflow, never()).qualified(callout, user, "FORMACION");
        verify(workflow, never()).qualified(callout, user, "GRADUADO");
    }

    private Map<String, Object> callout(String status) {
        return new HashMap<>(Map.of("id", calloutId, "status", status));
    }
}
