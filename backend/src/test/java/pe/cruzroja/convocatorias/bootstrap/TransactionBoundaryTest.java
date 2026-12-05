package pe.cruzroja.convocatorias.bootstrap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.*;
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
                                mock(CalloutRepository.class),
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
                                                context,
                                                mock(NotificationPublisher.class),
                                                tx)));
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
}
