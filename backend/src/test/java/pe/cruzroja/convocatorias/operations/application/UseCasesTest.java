package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import pe.cruzroja.convocatorias.communications.application.*;
import pe.cruzroja.convocatorias.communications.domain.Announcement;
import pe.cruzroja.convocatorias.communications.domain.NoticeRepository;
import pe.cruzroja.convocatorias.membership.application.*;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.Justification;
import pe.cruzroja.convocatorias.shared.application.*;

/** Ejecuta los casos de uso con puertos falsos: sin HTTP, Spring, JDBC ni PostgreSQL. */
class UseCasesTest {
    final UUID user = UUID.randomUUID(), callout = UUID.randomUUID(), chief = UUID.randomUUID();
    ExecutionContext context;
    NotificationPublisher notices;

    @BeforeEach
    void context() {
        context = mock(ExecutionContext.class);
        notices = mock(NotificationPublisher.class);
        when(context.actor()).thenReturn(new Actor(user, "VOLUNTARIO", false));
        when(context.now()).thenReturn(LocalDateTime.of(2030, 1, 1, 8, 0));
    }

    @Test
    void registrationHashesThroughAPortWithoutTouchingPersistenceDetails() {
        var repo = mock(VolunteerRepository.class);
        var passwords = mock(PasswordHasher.class);
        var participation = mock(ServiceParticipation.class);
        when(passwords.encode("contraseña-segura")).thenReturn("hash");
        var useCase =
                new AccountsUseCases(
                        repo,
                        passwords,
                        participation,
                        mock(GraduationEligibility.class),
                        mock(AnnualEnrollmentRepository.class),
                        context,
                        notices);
        var r =
                new AccountsUseCases.Registration(
                        new AccountsUseCases.Profile(
                                "Ana", "Torres", "ana@example.pe", "12345678", "Estudiante"),
                        "contraseña-segura",
                        "900000001");
        useCase.register(r);
        verify(repo).register(any(UUID.class), eq(r), eq("hash"));
        verifyNoInteractions(participation);
    }

    @Test
    void selfAssignmentNeverCallsARepository() {
        var repo = mock(CalloutRepository.class);
        var enrollments = mock(EnrollmentRepository.class);
        var useCase =
                new ServicesUseCases(
                        repo,
                        enrollments,
                        mock(ServiceMaintenance.class),
                        mock(CalloutWorkflow.class),
                        mock(MonthlyLedger.class),
                        mock(ImageInspector.class),
                        new UseCaseEnvironment(context, notices));
        assertThrows(
                AccessDenied.class,
                () ->
                        useCase.assign(
                                callout,
                                new EnrollmentUseCases.Assignment(user, "SOCORRISTA", true)));
        verifyNoInteractions(repo, enrollments);
    }

    @Test
    void schedulePdfIsProtectedWithoutEvenReadingTheSchedule() {
        var repo = mock(CalloutRepository.class);
        var useCase =
                new ServicesUseCases(
                        repo,
                        mock(EnrollmentRepository.class),
                        mock(ServiceMaintenance.class),
                        mock(CalloutWorkflow.class),
                        mock(MonthlyLedger.class),
                        mock(ImageInspector.class),
                        new UseCaseEnvironment(context, notices));
        assertThrows(AccessDenied.class, () -> useCase.schedulePdf(LocalDate.of(2030, 1, 1)));
        verifyNoInteractions(repo);
    }

    @Test
    void responsibleManagementKeepsChiefAuthorizationIndependentFromServices() {
        var repository = mock(CalloutRepository.class);
        var useCase =
                new ResponsibleManagement(
                        repository,
                        mock(EnrollmentRepository.class),
                        mock(CalloutWorkflow.class),
                        mock(MonthlyLedger.class),
                        context,
                        notices);

        assertThrows(AccessDenied.class, () -> useCase.candidates(callout));
        verifyNoInteractions(repository);
    }

    @Test
    void accountReviewCoordinatesServiceLocksBeforeSaving() {
        when(context.actor()).thenReturn(new Actor(chief, "JEFATURA", false));
        var repo = mock(VolunteerRepository.class);
        var participation = mock(ServiceParticipation.class);
        var profile = mock(pe.cruzroja.convocatorias.membership.application.VolunteerProfile.class);
        when(profile.graduated()).thenReturn(true);
        when(repo.profile(user)).thenReturn(profile);
        var useCase =
                new AccountsUseCases(
                        repo,
                        mock(PasswordHasher.class),
                        participation,
                        mock(GraduationEligibility.class),
                        mock(AnnualEnrollmentRepository.class),
                        context,
                        notices);
        useCase.review(
                user,
                new AccountsUseCases.Review(
                        "VOLUNTARIO", true, "ACTIVO", "Verificado", true, false));
        var order = inOrder(repo, participation);
        order.verify(participation).lockCommitments(user);
        order.verify(repo).lock(user);
        order.verify(repo).save(any(), eq("Verificado"));
        order.verify(participation).reevaluate(user);
    }

    @Test
    void chiefHasNoHoursTargetWithoutQueryingHours() {
        when(context.actor()).thenReturn(new Actor(chief, "JEFATURA", true));
        var records = mock(AttendanceRecordRepository.class);
        var reviews = mock(AttendanceReviewRepository.class);
        var justifications = mock(JustificationRepository.class);
        var reports = mock(MonthlyReportRepository.class);
        var directory = mock(AttendanceDirectoryRepository.class);
        var useCase =
                new AttendanceUseCases(
                        new AttendanceUseCases.Repositories(
                                records,
                                reviews,
                                justifications,
                                reports,
                                directory,
                                mock(EnrollmentRepository.class),
                                mock(CalloutRepository.class)),
                        mock(CalloutWorkflow.class),
                        mock(ServiceMaintenance.class),
                        mock(MonthlyLedger.class),
                        mock(GraduationSettings.class),
                        mock(ImageInspector.class),
                        new UseCaseEnvironment(context, notices));
        assertEquals(false, ((Map<?, ?>) useCase.progress()).get("applicable"));
        verifyNoInteractions(records, reviews, justifications, reports, directory);
    }

    @Test
    void justificationDecisionAppendsAnAdjustmentAfterMonthlyClosure() {
        when(context.actor()).thenReturn(new Actor(chief, "JEFATURA", false));
        var justifications = mock(JustificationRepository.class);
        var workflow = mock(CalloutWorkflow.class);
        var ledger = mock(MonthlyLedger.class);
        UUID justification = UUID.randomUUID();
        var start = LocalDateTime.of(2029, 12, 1, 8, 0);
        var j =
                Map.<String, Object>of(
                        "id",
                        justification,
                        "callout_id",
                        callout,
                        "volunteer_id",
                        user,
                        "status",
                        "PENDIENTE");
        when(justifications.justification(justification, false)).thenReturn(j);
        when(justifications.justification(justification, true)).thenReturn(j);
        var c = Map.<String, Object>of("id", callout, "start_at", start);
        when(workflow.locked(callout)).thenReturn(c);
        when(ledger.closed(c)).thenReturn(true);
        var attendance =
                new HashMap<String, Object>(
                        Map.of(
                                "id",
                                UUID.randomUUID(),
                                "start_at",
                                start,
                                "end_at",
                                start.plusHours(3),
                                "status",
                                "AUSENTE",
                                "policy_version",
                                2,
                                "justification_status",
                                "PENDIENTE",
                                "justification_kind",
                                "AUSENCIA"));
        when(justifications.justificationAttendance(justification)).thenReturn(attendance);
        var useCase =
                new AttendanceUseCases(
                        new AttendanceUseCases.Repositories(
                                mock(AttendanceRecordRepository.class),
                                mock(AttendanceReviewRepository.class),
                                justifications,
                                mock(MonthlyReportRepository.class),
                                mock(AttendanceDirectoryRepository.class),
                                mock(EnrollmentRepository.class),
                                mock(CalloutRepository.class)),
                        workflow,
                        mock(ServiceMaintenance.class),
                        ledger,
                        mock(GraduationSettings.class),
                        mock(ImageInspector.class),
                        new UseCaseEnvironment(context, notices));
        useCase.resolve(
                justification, new AttendanceUseCases.Resolution(true, "Evidencia verificada"));
        verify(justifications)
                .decision(
                        argThat(d -> d.before() == 6 && d.after() == 0 && d.actor().equals(chief)));
        verify(justifications)
                .adjustment(
                        eq(YearMonth.of(2029, 12)), eq(user), any(Justification.Decision.class));
        verify(notices)
                .publish(
                        eq(user),
                        eq("JUSTIFICACION"),
                        contains("aprobada"),
                        eq("/justifications?request=" + justification));
    }

    @Test
    void announcementDeliveryUsesTheNotificationPort() {
        when(context.actor()).thenReturn(new Actor(chief, "JEFATURA", false));
        var repo = mock(NoticeRepository.class);
        when(repo.recipients("TODOS")).thenReturn(List.of(user));
        new NoticesUseCases(repo, context, notices)
                .publish(new Announcement("Aviso", "Reunión de equipo", "TODOS"));
        verify(repo).save(any(UUID.class), any(Announcement.class), eq(chief));
        verify(notices)
                .publish(eq(user), eq("COMUNICADO"), contains("Reunión"), eq("/notifications"));
    }

    @Test
    void cancellationPersistsReasonAndNotifiesApplicant() {
        var repository = mock(CalloutRepository.class);
        var enrollments = mock(EnrollmentRepository.class);

        when(enrollments.applicants(callout)).thenReturn(List.of(Map.of("volunteer_id", user)));

        var workflow = new CalloutWorkflow(repository, enrollments, context, notices);

        var calloutData = new HashMap<String, Object>();
        calloutData.put("id", callout);
        calloutData.put("title", "Guardia de prueba");
        calloutData.put("created_by", chief);
        calloutData.put("responsible_id", chief);

        workflow.cancel(calloutData, "Cambio de fecha");

        verify(repository).cancel(callout, "Cambio de fecha");
        verify(notices)
                .publish(
                        eq(user),
                        eq("CONVOCATORIA"),
                        contains("Cambio de fecha"),
                        eq("/callouts/" + callout));
    }

    @Test
    void phoneUpdateUsesAuthenticatedActor() {
        var repository = mock(VolunteerRepository.class);
        var useCase =
                new AccountsUseCases(
                        repository,
                        mock(PasswordHasher.class),
                        mock(ServiceParticipation.class),
                        mock(GraduationEligibility.class),
                        mock(AnnualEnrollmentRepository.class),
                        context,
                        notices);

        var phone = new AccountsUseCases.Phone("+51 999 111 222");
        useCase.phone(phone);

        verify(repository).phone(user, phone.phone());
        verifyNoMoreInteractions(repository);
    }
}
