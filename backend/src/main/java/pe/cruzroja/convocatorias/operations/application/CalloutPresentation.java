package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.id;
import static pe.cruzroja.convocatorias.shared.application.Projection.text;

import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentStatus;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.UseCaseSupport;

/** Construye la representación pública de una convocatoria con lecturas por lote. */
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
        return presentAll(List.of(callout)).get(0);
    }

    /** Construye el filtro de visibilidad y presenta la página sin lecturas por resultado. */
    public CalloutPage<CalloutDetails> page(ServicesUseCases.CalloutSearch search) {
        var viewer =
                new CalloutQuery.Viewer(
                        actor().id(),
                        chief(),
                        actor().graduated() && "VOLUNTARIO".equals(actor().role()));
        var page =
                repository.page(
                        new CalloutQuery(
                                search.history(),
                                now(),
                                viewer,
                                search.search(),
                                search.statuses(),
                                search.page(),
                                search.size()));
        return page.withItems(presentAll(page.items()));
    }

    /** Equipos, inscripciones, teléfonos y elegibilidad se leen por lote, no por resultado. */
    public List<CalloutDetails> presentAll(List<CalloutView> callouts) {
        if (callouts.isEmpty()) return List.of();
        var ids = callouts.stream().map(CalloutView::id).toList();
        var rules = workflow.readingFor(callouts);
        var own = enrollments.byUserInCallouts(ids, actor().id());
        var phones = responsiblePhones(callouts, own);
        return callouts.stream()
                .map(c -> decorate(c, rules, own.getOrDefault(c.id(), List.of()), phones))
                .toList();
    }

    private CalloutDetails decorate(
            CalloutView callout,
            CalloutWorkflow rules,
            List<Map<String, Object>> own,
            Map<UUID, String> phones) {
        return new CalloutDetails(
                callout,
                rules.total(callout),
                rules.positions(callout),
                rules.canEdit(callout),
                rules.canOperate(callout),
                rules.canEdit(callout),
                rules.canOperate(callout),
                eligiblePositions(callout, rules),
                ownEnrollment(own).orElse(null),
                contact(callout, own, phones),
                rules.complete(callout) ? "COMPLETA" : "PENDIENTE",
                execution(callout));
    }

    private Map<UUID, String> responsiblePhones(
            List<CalloutView> callouts, Map<UUID, List<Map<String, Object>>> own) {
        var visible =
                callouts.stream()
                        .filter(c -> c.responsibleId() != null)
                        .filter(c -> canSeeContact(own.getOrDefault(c.id(), List.of())))
                        .map(CalloutView::id)
                        .toList();
        return visible.isEmpty() ? Map.of() : repository.responsiblePhones(visible);
    }

    private boolean canSeeContact(List<Map<String, Object>> own) {
        return chief()
                || !own.isEmpty()
                        && EnrollmentStatus.valueOf(text(own.get(0), STATUS))
                                == EnrollmentStatus.CONFIRMADA;
    }

    private List<String> eligiblePositions(CalloutView callout, CalloutWorkflow rules) {
        return CalloutWorkflow.AVAILABLE_POSITIONS.stream()
                .filter(position -> eligible(callout, position, rules))
                .toList();
    }

    private boolean eligible(CalloutView callout, String position, CalloutWorkflow rules) {
        return !Set.of("RESPONSABLE", "FORMACION").contains(position)
                && (!position.equals("GRADUADO") || rules.capacity(callout, "GRADUADO") > 0)
                && rules.qualified(callout, actor().id(), position);
    }

    private Optional<CalloutDetails.OwnEnrollment> ownEnrollment(List<Map<String, Object>> own) {
        if (own.isEmpty()) return Optional.empty();
        return Optional.of(
                new CalloutDetails.OwnEnrollment(
                        id(own.get(0), "id"),
                        text(own.get(0), STATUS),
                        text(own.get(0), "position")));
    }

    private String contact(
            CalloutView callout, List<Map<String, Object>> own, Map<UUID, String> phones) {
        String phone = canSeeContact(own) ? phones.get(callout.id()) : null;
        return phone != null && !phone.isBlank() ? phone : "Consultar a jefatura";
    }

    private String execution(CalloutView callout) {
        var status = CalloutStatus.parse(callout.status());
        if (status == CalloutStatus.CANCELADA) return "CANCELADO";
        if (callout.closedAt() != null || status == CalloutStatus.FINALIZADA) return "FINALIZADO";
        if (callout.openedAt() != null) return "EN CURSO";
        return "PROGRAMADO";
    }
}
