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
    private final CalloutRepository repository;
    private final EnrollmentRepository enrollments;
    private final CalloutWorkflow workflow;

    public CalloutPresentation(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            ExecutionContext context) {
        super(context, null);
        this.repository = repository;
        this.enrollments = enrollments;
        this.workflow = workflow;
    }

    public Map<String, Object> present(Map<String, Object> callout) {
        callout.put("total_volunteers", workflow.total(callout));
        callout.put("positions", workflow.positions(callout));
        callout.put("can_edit", workflow.canEdit(callout));
        callout.put("can_operate", workflow.canOperate(callout));
        callout.put("can_view_team", workflow.canEdit(callout));
        callout.put("can_upload_photo", workflow.canOperate(callout));
        callout.put("eligible_positions", eligiblePositions(callout));
        var own = enrollments.byUser(id(callout, "id"), actor().id(), false);
        // Preserve the public null contract: an empty JSON object is truthy in the UI.
        callout.put("my_enrollment", ownEnrollment(own).orElse(null));
        callout.put("contact", contact(callout, own));
        callout.put("coverage", workflow.complete(callout) ? "COMPLETA" : "PENDIENTE");
        callout.put("execution", execution(callout));
        return callout;
    }

    private List<String> eligiblePositions(Map<String, Object> callout) {
        return CalloutWorkflow.AVAILABLE_POSITIONS.stream()
                .filter(position -> eligible(callout, position))
                .toList();
    }

    private boolean eligible(Map<String, Object> callout, String position) {
        return !Set.of("RESPONSABLE", "FORMACION").contains(position)
                && (!position.equals("GRADUADO") || workflow.capacity(callout, "GRADUADO") > 0)
                && workflow.qualified(callout, actor().id(), position);
    }

    private Optional<Map<String, Object>> ownEnrollment(List<Map<String, Object>> own) {
        if (own.isEmpty()) return Optional.empty();
        return Optional.of(
                Map.of(
                        "id",
                        own.get(0).get("id"),
                        STATUS,
                        own.get(0).get(STATUS),
                        "position",
                        own.get(0).get("position")));
    }

    private String contact(Map<String, Object> callout, List<Map<String, Object>> own) {
        if ((chief()
                        || !own.isEmpty()
                                && EnrollmentStatus.valueOf(text(own.get(0), STATUS))
                                        == EnrollmentStatus.CONFIRMADA)
                && callout.get("responsible_id") != null) {
            String phone =
                    repository.responsiblePhone(id(callout, "id"), id(callout, "responsible_id"));
            if (phone != null && !phone.isBlank()) return phone;
        }
        return "Consultar a jefatura";
    }

    private String execution(Map<String, Object> callout) {
        var status = CalloutStatus.parse(text(callout, STATUS));
        if (status == CalloutStatus.CANCELADA) return "CANCELADO";
        if (callout.get("closed_at") != null || status == CalloutStatus.FINALIZADA)
            return "FINALIZADO";
        if (callout.get("opened_at") != null) return "EN CURSO";
        return "PROGRAMADO";
    }
}
