package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.id;
import static pe.cruzroja.convocatorias.shared.application.Projection.text;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentStatus;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.UseCaseSupport;

/** Construye la representación pública de una convocatoria. */
public class CalloutPresentation extends UseCaseSupport {
    private static final String STATUS = "status";
    private static final String RESPONSIBLE_ID = "responsible_id";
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
        presentAll(List.of(callout));
        return callout;
    }

    /**
     * Presenta una página con un número fijo de lecturas: equipos, inscripciones propias, teléfonos
     * y elegibilidad se cargan por lote en lugar de consultarse por cada convocatoria.
     */
    public List<Map<String, Object>> presentAll(List<Map<String, Object>> callouts) {
        if (callouts.isEmpty()) return List.of();
        var ids = callouts.stream().map(c -> id(c, "id")).toList();
        var rules = workflow.reading(PreloadedCalloutFacts.load(repository, callouts));
        var own = enrollments.byUserInCallouts(ids, actor().id());
        var phones = responsiblePhones(callouts, own);
        for (var callout : callouts)
            decorate(callout, rules, own.getOrDefault(id(callout, "id"), List.of()), phones);
        return callouts;
    }

    private void decorate(
            Map<String, Object> callout,
            CalloutWorkflow rules,
            List<Map<String, Object>> own,
            Map<UUID, String> phones) {
        callout.put("total_volunteers", rules.total(callout));
        callout.put("positions", rules.positions(callout));
        callout.put("can_edit", rules.canEdit(callout));
        callout.put("can_operate", rules.canOperate(callout));
        callout.put("can_view_team", rules.canEdit(callout));
        callout.put("can_upload_photo", rules.canOperate(callout));
        callout.put("eligible_positions", eligiblePositions(callout, rules));
        // Preserve the public null contract: an empty JSON object is truthy in the UI.
        callout.put("my_enrollment", ownEnrollment(own).orElse(null));
        callout.put("contact", contact(callout, own, phones));
        callout.put("coverage", rules.complete(callout) ? "COMPLETA" : "PENDIENTE");
        callout.put("execution", execution(callout));
    }

    /** Solo se consulta el teléfono de las convocatorias donde el actor puede verlo. */
    private Map<UUID, String> responsiblePhones(
            List<Map<String, Object>> callouts, Map<UUID, List<Map<String, Object>>> own) {
        var visible =
                callouts.stream()
                        .filter(c -> c.get(RESPONSIBLE_ID) != null)
                        .filter(c -> canSeeContact(own.getOrDefault(id(c, "id"), List.of())))
                        .map(c -> id(c, "id"))
                        .toList();
        return visible.isEmpty() ? Map.of() : repository.responsiblePhones(visible);
    }

    private boolean canSeeContact(List<Map<String, Object>> own) {
        return chief()
                || !own.isEmpty()
                        && EnrollmentStatus.valueOf(text(own.get(0), STATUS))
                                == EnrollmentStatus.CONFIRMADA;
    }

    private List<String> eligiblePositions(Map<String, Object> callout, CalloutWorkflow rules) {
        return CalloutWorkflow.AVAILABLE_POSITIONS.stream()
                .filter(position -> eligible(callout, position, rules))
                .toList();
    }

    private boolean eligible(Map<String, Object> callout, String position, CalloutWorkflow rules) {
        return !Set.of("RESPONSABLE", "FORMACION").contains(position)
                && (!position.equals("GRADUADO") || rules.capacity(callout, "GRADUADO") > 0)
                && rules.qualified(callout, actor().id(), position);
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

    private String contact(
            Map<String, Object> callout,
            List<Map<String, Object>> own,
            Map<UUID, String> phones) {
        String phone = canSeeContact(own) ? phones.get(id(callout, "id")) : null;
        return phone != null && !phone.isBlank() ? phone : "Consultar a jefatura";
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
