package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.id;
import static pe.cruzroja.convocatorias.shared.application.Projection.text;
import static pe.cruzroja.convocatorias.shared.domain.Rules.required;
import static pe.cruzroja.convocatorias.shared.domain.Rules.valid;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentStatus;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.NotificationPublisher;
import pe.cruzroja.convocatorias.shared.application.UseCaseSupport;

/** Asigna, cambia y consulta responsables de convocatorias. */
public class ResponsibleManagement extends UseCaseSupport {
    private final CalloutReadRepository repository;
    private final CalloutResponsibleRepository responsible;
    private final EnrollmentRepository enrollments;
    private final CalloutWorkflow workflow;
    private final MonthlyLedger ledger;

    public ResponsibleManagement(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ExecutionContext context,
            NotificationPublisher notifications) {
        this(repository, repository, enrollments, workflow, ledger, context, notifications);
    }

    public ResponsibleManagement(
            CalloutReadRepository repository,
            CalloutResponsibleRepository responsible,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = repository;
        this.responsible = responsible;
        this.enrollments = enrollments;
        this.workflow = workflow;
        this.ledger = ledger;
    }

    public record Responsible(UUID userId) {}

    public record ResponsibleChange(UUID expectedResponsibleId, UUID userId, String reason) {
        public ResponsibleChange {
            valid(expectedResponsibleId != null, "Indica el responsable actual.");
            required(reason, 2000, "Motivo");
        }
    }

    public List<Map<String, Object>> candidates(UUID calloutId) {
        require(chief(), "Solo jefatura asigna responsables.");
        var callout = repository.snapshot(calloutId, false);
        return responsible.responsibleCandidates(calloutId).stream()
                .filter(user -> !workflow.overlap(callout, id(user, "id")))
                .toList();
    }

    public void assign(UUID calloutId, Responsible request) {
        require(chief(), "Solo jefatura asigna responsables.");
        var callout = workflow.locked(calloutId);
        workflow.model(callout).requireInitialResponsible(request.userId());
        setResponsible(callout, request.userId(), "Asignación inicial por jefatura");
    }

    public void change(UUID calloutId, ResponsibleChange request) {
        require(chief(), "Solo jefatura cambia o retira responsables.");
        var callout = workflow.locked(calloutId);
        workflow.model(callout)
                .requireResponsibleChange(
                        request.expectedResponsibleId(), request.userId(), request.reason());
        setResponsible(callout, request.userId(), request.reason());
    }

    public List<Map<String, Object>> history(UUID calloutId) {
        require(chief(), "Solo jefatura consulta el historial de responsables.");
        return responsible.responsibleHistory(calloutId);
    }

    private void setResponsible(CalloutView callout, UUID user, String reason) {
        UUID calloutId = callout.id();
        ledger.ensureOpen(callout);
        valid(
                user == null || callout.kind().equals("SERVICIO"),
                "El ingreso no requiere un responsable de servicio.");
        var status = CalloutStatus.parse(callout.status());
        valid(
                callout.startAt().isAfter(now())
                        && callout.openedAt() == null
                        && status != CalloutStatus.CANCELADA
                        && status != CalloutStatus.FINALIZADA,
                "Asigna al responsable antes del servicio.");
        if (user != null) {
            enrollments.lockVolunteer(user);
            valid(
                    workflow.qualified(callout, user, "RESPONSABLE"),
                    "El responsable debe ser un voluntario graduado activo.");
            var own = enrollments.byUser(calloutId, user, false);
            valid(
                    own.size() == 1
                            && EnrollmentStatus.valueOf(text(own.get(0), "status"))
                                    == EnrollmentStatus.CONFIRMADA
                            && Set.of("SOCORRISTA", "GRADUADO", "FORMACION")
                                    .contains(own.get(0).get("position")),
                    "Primero inscribe a la persona como voluntario general en esta convocatoria.");
            valid(
                    !workflow.overlap(callout, user),
                    "El responsable tiene otro servicio en ese horario.");
            valid(
                    workflow.canAdmit(callout, user, "RESPONSABLE", user),
                    "El responsable debe caber dentro del total sin ocupar el espacio reservado para piloto o radioperador.");
            valid(
                    !enrollments.replacementRequested(calloutId, user),
                    "Resuelve primero la solicitud de reemplazo de esta persona.");
        }
        responsible.changeResponsible(
                calloutId, callout.responsibleId(), user, actor().id(), now(), reason);
        workflow.synchronize(workflow.locked(calloutId));
        workflow.announce(workflow.locked(calloutId), "Responsable actualizado por jefatura.");
    }
}
