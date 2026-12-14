package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.ServiceRules;
import pe.cruzroja.convocatorias.shared.application.*;

public class ServiceMaintenance extends UseCaseSupport {
    private static final String VOLUNTEER_ID = "volunteer_id";

    private final MaintenanceRepository repository;
    private final CalloutWorkflow workflow;
    private final MonthlyLedger ledger;

    public ServiceMaintenance(
            MaintenanceRepository repository,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = repository;
        this.workflow = workflow;
        this.ledger = ledger;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void runMaintenance() {
        for (var callout : repository.lockDue(now())) refreshCallout(callout);
        preparePreviousMonth();
    }

    private void refreshCallout(CalloutView callout) {
        if (ledger.closed(callout) || cancelIncompleteCallout(callout)) return;
        expirePendingEnrollments(callout);
        if (!requiresAttendanceClosure(callout)) return;
        registerAbsences(callout);
        if (!callout.endAt().plusDays(7).isAfter(now())) {
            for (var attendance : repository.lockPendingAttendance(callout.id()))
                confirmAttendance(callout, attendance);
        }
    }

    private boolean cancelIncompleteCallout(CalloutView callout) {
        if (!CalloutStatus.parse(callout.status()).isPublished() || callout.openedAt() != null)
            return false;
        workflow.synchronize(callout);
        if (callout.deadline().isAfter(now()) || workflow.complete(callout)) return false;
        workflow.cancel(
                callout,
                "No se completaron los puestos obligatorios antes del cierre de inscripciones.");
        return true;
    }

    private void expirePendingEnrollments(CalloutView callout) {
        // Preserve the read/lock order: pending rows are loaded before checking the start time.
        var pending = repository.pendingEnrollments(callout.id());
        for (var enrollment : pending) {
            if (!callout.startAt().isAfter(now())) {
                repository.expire(id(enrollment, "id"), now());
                notifyUser(
                        id(enrollment, VOLUNTEER_ID),
                        "INSCRIPCION",
                        callout.title() + ": solicitud rechazada al inicio.",
                        "/services?enrollment=" + enrollment.get("id"));
            }
        }
    }

    private boolean requiresAttendanceClosure(CalloutView callout) {
        var status = CalloutStatus.parse(callout.status());
        return !callout.endAt().isAfter(now())
                && callout.kind().equals("SERVICIO")
                && status != CalloutStatus.CANCELADA
                && (callout.openedAt() != null || status == CalloutStatus.FINALIZADA);
    }

    private void registerAbsences(CalloutView callout) {
        UUID calloutId = callout.id();
        for (var enrollment : repository.accepted(calloutId)) {
            UUID volunteer = id(enrollment, VOLUNTEER_ID);
            UUID responsible =
                    callout.responsibleId() == null ? volunteer : callout.responsibleId();
            repository.ensureAbsence(id(enrollment, "id"), volunteer, calloutId, responsible);
        }
        repository.markUnattended(calloutId);
    }

    private void confirmAttendance(CalloutView callout, Map<String, Object> attendance) {
        boolean complete =
                time(attendance, "check_in") != null && time(attendance, "check_out") != null;
        double hours =
                complete
                        ? ServiceRules.serviceCredit(
                                callout.startAt(),
                                callout.endAt(),
                                time(attendance, "check_in"),
                                time(attendance, "check_out"))
                        : 0;
        repository.autoConfirm(id(attendance, "id"), complete, hours);
        notifyUser(
                id(attendance, VOLUNTEER_ID),
                "ASISTENCIA",
                "Asistencia cerrada a los 7 días: " + hours + " h. " + callout.title(),
                "/services?attendance=" + attendance.get("id"));
    }

    private void preparePreviousMonth() {
        var month = YearMonth.from(now()).minusMonths(1);
        if (repository.prepareReport(month))
            for (var user : repository.chiefs())
                notifyUser(
                        user,
                        "REPORTE",
                        "Reporte de "
                                + month
                                + " disponible para aprobación. Publicar entre el 1 y el 3.",
                        "/reports?month=" + month);
    }
}
