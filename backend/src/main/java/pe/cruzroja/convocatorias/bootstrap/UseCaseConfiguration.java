package pe.cruzroja.convocatorias.bootstrap;

import java.time.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.annotation.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.*;
import pe.cruzroja.convocatorias.administration.application.*;
import pe.cruzroja.convocatorias.administration.domain.AdministrationRepository;
import pe.cruzroja.convocatorias.communications.application.*;
import pe.cruzroja.convocatorias.communications.domain.NoticeRepository;
import pe.cruzroja.convocatorias.membership.application.*;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.*;

/** Composition root: el framework construye/decorara el núcleo, nunca al revés. */
@Configuration
public class UseCaseConfiguration {
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("America/Lima"));
    }

    @Bean
    CalloutWorkflow calloutWorkflow(
            CalloutReadRepository r,
            CalloutCommandRepository commands,
            CalloutEligibilityRepository eligibility,
            CalloutResponsibleRepository responsible,
            EnrollmentRepository e,
            ExecutionContext c,
            NotificationPublisher n) {
        return new CalloutWorkflow(r, commands, eligibility, responsible, e, c, n);
    }

    @Bean
    MonthlyLedger monthlyLedger(MonthlyReportClosureRepository r) {
        return new MonthlyLedger(r);
    }

    @Bean
    EnrollmentUseCases enrollments(
            CalloutReadRepository r,
            EnrollmentRepository e,
            CalloutWorkflow w,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(new EnrollmentUseCases(r, e, w, c, n), tx, "enroll", "assign");
    }

    @Bean
    ResponsibleManagement responsibleManagement(
            CalloutReadRepository r,
            CalloutResponsibleRepository responsible,
            EnrollmentRepository e,
            CalloutWorkflow w,
            MonthlyLedger l,
            ExecutionContext c,
            NotificationPublisher n) {
        return new ResponsibleManagement(r, responsible, e, w, l, c, n);
    }

    @Bean
    CalloutPresentation calloutPresentation(
            CalloutReadRepository r,
            EnrollmentRepository e,
            CalloutWorkflow w,
            ExecutionContext c) {
        return new CalloutPresentation(r, e, w, c);
    }

    @Bean
    CalloutDocuments calloutDocuments(
            CalloutReadRepository r,
            CalloutPresentation p,
            CalloutWorkflow w,
            EnrollmentRepository e,
            ExecutionContext c,
            NotificationPublisher n) {
        return new CalloutDocuments(r, p, w, e, c, n);
    }

    @Bean
    ReplacementUseCases replacements(
            JustificationRepository j,
            AttendanceDirectoryRepository d,
            EnrollmentRepository e,
            CalloutWorkflow w,
            MonthlyLedger l,
            ImageInspector i,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new ReplacementUseCases(j, d, e, w, l, i, new UseCaseEnvironment(c, n)),
                tx,
                "submit",
                "resolve",
                "detail",
                "candidates");
    }

    @Bean
    ServiceMaintenance maintenance(
            MaintenanceRepository r,
            CalloutWorkflow w,
            MonthlyLedger l,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(new ServiceMaintenance(r, w, l, c, n), tx, "runMaintenance");
    }

    @Bean
    ServicesUseCases.Ports servicePorts(
            CalloutReadRepository reads,
            CalloutCommandRepository commands,
            CalloutEligibilityRepository eligibility,
            ServiceCodeRepository codes,
            CalloutPhotoRepository photos) {
        return new ServicesUseCases.Ports(reads, commands, eligibility, codes, photos);
    }

    @Bean
    ServicesUseCases services(
            ServicesUseCases.Ports r,
            EnrollmentRepository e,
            CalloutWorkflow w,
            ImageInspector i,
            EnrollmentUseCases registration,
            ResponsibleManagement responsibleManagement,
            CalloutPresentation presentation,
            CalloutDocuments documents,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new ServicesUseCases(
                        r,
                        e,
                        w,
                        i,
                        new ServicesUseCases.Collaborators(
                                registration, responsibleManagement, presentation, documents),
                        new UseCaseEnvironment(c, n)),
                tx,
                "create",
                "edit",
                "status",
                "enroll",
                "assign",
                "cancellation",
                "review",
                "operation",
                "photo",
                "responsible",
                "changeResponsible");
    }

    record ServiceRepositories(
            CalloutRepository callouts,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ImageInspector imageInspector) {}

    record ServiceRuntime(
            ExecutionContext context,
            NotificationPublisher notifications,
            PlatformTransactionManager transactions) {}

    record ServiceDependencies(ServiceRepositories repositories, ServiceRuntime runtime) {}

    ServicesUseCases services(ServiceDependencies dependencies) {
        var repositories = dependencies.repositories();
        var runtime = dependencies.runtime();
        var r = repositories.callouts();
        var e = repositories.enrollments();
        var w = repositories.workflow();
        var l = repositories.ledger();
        var i = repositories.imageInspector();
        var c = runtime.context();
        var n = runtime.notifications();
        var tx = runtime.transactions();
        var presentation = new CalloutPresentation(r, e, w, c);
        return services(
                new ServicesUseCases.Ports(r, r, r, r, r),
                e,
                w,
                i,
                new EnrollmentUseCases(r, e, w, c, n),
                new ResponsibleManagement(r, e, w, l, c, n),
                presentation,
                new CalloutDocuments(r, presentation, w, e, c, n),
                c,
                n,
                tx);
    }

    @Bean
    AttendanceBalances attendanceBalances(
            MonthlyReportRepository reports,
            AttendanceDirectoryRepository directory,
            MonthlyLedger l,
            ExecutionContext c) {
        return new AttendanceBalances(reports, directory, l, c);
    }

    @Bean
    GraduationTracking graduationTracking(
            AttendanceBalances balances,
            MonthlyReportRepository reports,
            AttendanceDirectoryRepository directory,
            GraduationSettings settings,
            ExecutionContext c,
            NotificationPublisher n) {
        return new GraduationTracking(
                balances, reports, directory, settings, new UseCaseEnvironment(c, n));
    }

    @Bean
    AttendanceUseCases attendance(
            AttendanceRecordRepository records,
            AttendanceReviewRepository reviews,
            AttendanceDirectoryRepository directory,
            EnrollmentRepository e,
            CalloutReadRepository callouts,
            CalloutWorkflow w,
            MonthlyLedger l,
            GraduationTracking graduation,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new AttendanceUseCases(
                        new AttendanceUseCases.Repositories(
                                records, reviews, directory, e, callouts),
                        w,
                        l,
                        graduation,
                        new UseCaseEnvironment(c, n)),
                tx,
                "mark",
                "confirm",
                "correction",
                "rejectReview");
    }

    @Bean
    JustificationUseCases justifications(
            AttendanceRecordRepository records,
            JustificationRepository justifications,
            AttendanceDirectoryRepository directory,
            CalloutWorkflow w,
            MonthlyLedger l,
            ImageInspector images,
            GraduationTracking graduation,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new JustificationUseCases(
                        new JustificationUseCases.Repositories(records, justifications, directory),
                        w,
                        l,
                        images,
                        graduation,
                        new UseCaseEnvironment(c, n)),
                tx,
                "justify",
                "resolve");
    }

    @Bean
    AttendanceReportUseCases attendanceReports(
            AttendanceBalances balances,
            MonthlyReportRepository reports,
            AttendanceDirectoryRepository directory,
            MonthlyLedger l,
            ExecutionContext c,
            NotificationPublisher n) {
        return new AttendanceReportUseCases(
                balances, reports, directory, l, new UseCaseEnvironment(c, n));
    }

    @Bean
    MonthlyClosureUseCases monthlyClosure(
            AttendanceBalances balances,
            MonthlyReportRepository reports,
            AttendanceDirectoryRepository directory,
            ServiceMaintenance m,
            MonthlyLedger l,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new MonthlyClosureUseCases(
                        balances, reports, directory, m, l, new UseCaseEnvironment(c, n)),
                tx,
                "approve");
    }

    @Bean
    MaterialsUseCases materials(
            MaterialRepository r,
            CalloutReadRepository callouts,
            CalloutWorkflow w,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new MaterialsUseCases(r, callouts, w, c, n), tx, "request", "handover");
    }

    @Bean
    AccountsUseCases accounts(
            VolunteerRepository r,
            PasswordHasher p,
            CalloutWorkflow participation,
            GraduationEligibility graduation,
            AnnualEnrollmentRepository cycles,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(
                new AccountsUseCases(r, p, participation, graduation, cycles, c, n),
                tx,
                "register",
                "phone",
                "change",
                "resolveProfile",
                "review");
    }

    @Bean
    AnnualEnrollmentUseCases annualEnrollments(
            AnnualEnrollmentRepository r,
            VolunteerRepository v,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(new AnnualEnrollmentUseCases(r, v, c, n), tx, "register");
    }

    @Bean
    AdministrationUseCases administration(
            AdministrationRepository r,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(new AdministrationUseCases(r, c, n), tx, "update");
    }

    @Bean
    NoticesUseCases notices(
            NoticeRepository r,
            ExecutionContext c,
            NotificationPublisher n,
            PlatformTransactionManager tx) {
        return transactional(new NoticesUseCases(r, c, n), tx, "publish", "read");
    }

    private static <T> T transactional(
            T target, PlatformTransactionManager manager, String... writes) {
        var source = new NameMatchTransactionAttributeSource();
        var attribute = new RuleBasedTransactionAttribute();
        for (String method : writes) source.addTransactionalMethod(method, attribute);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(manager);
        interceptor.setTransactionAttributeSource(source);
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(interceptor);
        @SuppressWarnings("unchecked")
        T result = (T) proxy.getProxy();
        return result;
    }
}
