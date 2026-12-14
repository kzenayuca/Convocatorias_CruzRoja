package pe.cruzroja.convocatorias.bootstrap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Modifier;
import java.time.*;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.support.AopUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.ServiceWindow;
import pe.cruzroja.convocatorias.operations.domain.TeamCapacity;
import pe.cruzroja.convocatorias.shared.application.*;

class TransactionBoundaryTest {
    @Test
    void servicesRetainTheCollaboratorsInjectedBySpring() {
        var tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var registration = mock(EnrollmentUseCases.class);
        var responsible = mock(ResponsibleManagement.class);
        var documents = mock(CalloutDocuments.class);
        var service =
                new UseCaseConfiguration()
                        .services(
                                mock(ServicesUseCases.Ports.class),
                                mock(EnrollmentRepository.class),
                                mock(CalloutWorkflow.class),
                                mock(ImageInspector.class),
                                registration,
                                responsible,
                                mock(CalloutPresentation.class),
                                documents,
                                mock(ExecutionContext.class),
                                mock(NotificationPublisher.class),
                                tx);
        UUID callout = UUID.randomUUID();
        var assignment = new EnrollmentUseCases.Assignment(UUID.randomUUID(), "SOCORRISTA", true);
        service.assign(callout, assignment);
        service.responsibleCandidates(callout);
        var date = LocalDate.of(2030, 1, 1);
        service.schedulePdf(date);

        verify(registration).assign(callout, assignment);
        verify(responsible).candidates(callout);
        verify(documents).schedulePdf(date);
    }

    @Test
    void enrollmentQueryLeavesMaintenanceToItsTransactionalCommand() {
        var enrollments = mock(EnrollmentRepository.class);
        var maintenanceRepository = mock(MaintenanceRepository.class);
        var tx = mock(PlatformTransactionManager.class);
        var transaction = new SimpleTransactionStatus();
        when(tx.getTransaction(any())).thenReturn(transaction);
        var context = mock(ExecutionContext.class);
        var volunteer = UUID.randomUUID();
        var now = LocalDateTime.of(2030, 1, 1, 8, 0);
        when(context.actor()).thenReturn(new Actor(volunteer, "VOLUNTARIO", false));
        when(context.now()).thenReturn(now);
        var workflow = mock(CalloutWorkflow.class);
        var ledger = mock(MonthlyLedger.class);
        var notifications = mock(NotificationPublisher.class);
        var configuration = new UseCaseConfiguration();
        var services =
                configuration.services(
                        new UseCaseConfiguration.ServiceDependencies(
                                new UseCaseConfiguration.ServiceRepositories(
                                        mock(CalloutRepository.class),
                                        enrollments,
                                        workflow,
                                        ledger,
                                        mock(ImageInspector.class)),
                                new UseCaseConfiguration.ServiceRuntime(
                                        context, notifications, tx)));
        var maintenance =
                configuration.maintenance(
                        maintenanceRepository, workflow, ledger, context, notifications, tx);

        services.mine();
        verify(enrollments).mine(volunteer);
        verifyNoInteractions(maintenanceRepository, tx);

        maintenance.runMaintenance();
        var order = inOrder(tx, maintenanceRepository);
        order.verify(tx).getTransaction(any());
        order.verify(maintenanceRepository).lockDue(now);
        order.verify(maintenanceRepository).prepareReport(YearMonth.from(now).minusMonths(1));
        order.verify(tx).commit(transaction);
    }

    @Test
    void frameworkDecoratorRollsBackWhenAUseCaseFailsAfterSaving() {
        var repository = mock(CalloutRepository.class);
        var tx = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(tx.getTransaction(any())).thenReturn(status);
        var context = mock(ExecutionContext.class);
        when(context.actor()).thenReturn(new Actor(UUID.randomUUID(), "JEFATURA", false));
        when(context.now()).thenReturn(LocalDateTime.of(2030, 1, 1, 8, 0));
        doThrow(new IllegalStateException("Código reservado"))
                .when(repository)
                .recordCode(any(), any(), any(), any());
        when(repository.nextCodeSequence("I", 2030)).thenReturn(1);
        var service =
                new UseCaseConfiguration()
                        .services(
                                new UseCaseConfiguration.ServiceDependencies(
                                        new UseCaseConfiguration.ServiceRepositories(
                                                repository,
                                                mock(EnrollmentRepository.class),
                                                mock(CalloutWorkflow.class),
                                                mock(MonthlyLedger.class),
                                                mock(ImageInspector.class)),
                                        new UseCaseConfiguration.ServiceRuntime(
                                                context, mock(NotificationPublisher.class), tx)));
        var start = LocalDateTime.of(2030, 1, 5, 8, 0);
        var command =
                new ServicesUseCases.Callout(
                        "Guardia",
                        "Apoyo comunitario",
                        new ServiceWindow(start, start.plusHours(3), start.minusDays(1)),
                        "Arequipa",
                        "Curso afín",
                        new TeamCapacity(2, 0, 0, 0),
                        "SERVICIO",
                        "Salud",
                        "T-001",
                        "Guardia",
                        "I");
        assertThrows(IllegalStateException.class, () -> service.create(command));
        verify(repository).create(any(), eq(command), any(), eq("I-ENE-2030-001"));
        verify(tx).rollback(status);
        verify(tx, never()).commit(any());
    }

    @Test
    void attendanceUseCasesKeepTheirTransactionalCommandsAfterTheSplit() {
        var configuration = new UseCaseConfiguration();
        var tx = mock(PlatformTransactionManager.class);
        var context = mock(ExecutionContext.class);
        var notifications = mock(NotificationPublisher.class);
        var reports = mock(MonthlyReportRepository.class);
        var directory = mock(AttendanceDirectoryRepository.class);
        var records = mock(AttendanceRecordRepository.class);
        var workflow = mock(CalloutWorkflow.class);
        var ledger = mock(MonthlyLedger.class);
        var balances = configuration.attendanceBalances(reports, directory, ledger, context);
        var graduation =
                configuration.graduationTracking(
                        balances,
                        reports,
                        directory,
                        mock(GraduationSettings.class),
                        context,
                        notifications);

        assertTransactional(
                configuration.attendance(
                        records,
                        mock(AttendanceReviewRepository.class),
                        directory,
                        mock(EnrollmentRepository.class),
                        mock(CalloutRepository.class),
                        workflow,
                        ledger,
                        graduation,
                        context,
                        notifications,
                        tx),
                Set.of("mark", "confirm", "correction", "rejectReview"));
        assertTransactional(
                configuration.justifications(
                        records,
                        mock(JustificationRepository.class),
                        directory,
                        workflow,
                        ledger,
                        mock(ImageInspector.class),
                        graduation,
                        context,
                        notifications,
                        tx),
                Set.of("justify", "resolve"));
        assertTransactional(
                configuration.monthlyClosure(
                        balances,
                        reports,
                        directory,
                        mock(ServiceMaintenance.class),
                        ledger,
                        context,
                        notifications,
                        tx),
                Set.of("approve"));
    }

    /** Solo los comandos de escritura abren transacción; las consultas quedan fuera. */
    private static void assertTransactional(Object useCase, Set<String> commands) {
        var interceptor = (TransactionInterceptor) ((Advised) useCase).getAdvisors()[0].getAdvice();
        var attributes = interceptor.getTransactionAttributeSource();
        Class<?> target = AopUtils.getTargetClass(useCase);
        for (var method : target.getDeclaredMethods())
            if (Modifier.isPublic(method.getModifiers()))
                assertEquals(
                        commands.contains(method.getName()),
                        attributes.getTransactionAttribute(method, target) != null,
                        target.getSimpleName() + "." + method.getName());
    }
}
