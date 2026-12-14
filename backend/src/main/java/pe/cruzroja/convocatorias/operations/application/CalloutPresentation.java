package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.id;
import static pe.cruzroja.convocatorias.shared.application.Projection.text;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentStatus;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.UseCaseSupport;

/** Construye la representación pública de una convocatoria. */
public class CalloutPresentation extends UseCaseSupport {
    private static final String STATUS = "status";
    private final CalloutReadRepository repository;
    private final EnrollmentRepository enrollments;
    private final CalloutWorkflow workflow;

    public CalloutPresentation(
            CalloutReadRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            ExecutionContext context) {
        super(context, null);
        this.repository = repository;
        this.enrollments = enrollments;
        this.workflow = workflow;
    }

    public CalloutDetails present(CalloutView callout) {
        var own = enrollments.byUser(callout.id(), actor().id(), false);
        return new CalloutDetails(
                callout,
                workflow.total(callout),
                workflow.positions(callout),
                workflow.canEdit(callout),
                workflow.canOperate(callout),
                workflow.canEdit(callout),
                workflow.canOperate(callout),
                eligiblePositions(callout),
                ownEnrollment(own).orElse(null),
                contact(callout, own),
                workflow.complete(callout) ? "COMPLETA" : "PENDIENTE",
                execution(callout));
    }

    private List<String> eligiblePositions(CalloutView callout) {
        return CalloutWorkflow.AVAILABLE_POSITIONS.stream()
                .filter(position -> eligible(callout, position))
                .toList();
    }

    private boolean eligible(CalloutView callout, String position) {
        return !Set.of("RESPONSABLE", "FORMACION").contains(position)
                && (!position.equals("GRADUADO") || workflow.capacity(callout, "GRADUADO") > 0)
                && workflow.qualified(callout, actor().id(), position);
    }

    private Optional<CalloutDetails.OwnEnrollment> ownEnrollment(List<Map<String, Object>> own) {
        if (own.isEmpty()) return Optional.empty();
        return Optional.of(
                new CalloutDetails.OwnEnrollment(
                        id(own.get(0), "id"),
                        text(own.get(0), STATUS),
                        text(own.get(0), "position")));
    }

    private String contact(CalloutView callout, List<Map<String, Object>> own) {
        if ((chief()
                        || !own.isEmpty()
                                && EnrollmentStatus.valueOf(text(own.get(0), STATUS))
                                        == EnrollmentStatus.CONFIRMADA)
                && callout.responsibleId() != null) {
            String phone = repository.responsiblePhone(callout.id(), callout.responsibleId());
            if (phone != null && !phone.isBlank()) return phone;
        }
        return "Consultar a jefatura";
    }

    private String execution(CalloutView callout) {
        var status = CalloutStatus.parse(callout.status());
        if (status == CalloutStatus.CANCELADA) return "CANCELADO";
        if (callout.closedAt() != null || status == CalloutStatus.FINALIZADA) return "FINALIZADO";
        if (callout.openedAt() != null) return "EN CURSO";
        return "PROGRAMADO";
    }
}
