package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;

import java.time.LocalDateTime;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Servicio de aplicación compartido por casos de uso, no un controlador ni repositorio SQL. */
public class CalloutWorkflow extends UseCaseSupport implements ServiceParticipation {
    private static final String FORMACION = "FORMACION";
    private static final String GRADUADO = "GRADUADO";
    private static final String RADIOPERADOR = "RADIOPERADOR";
    private static final String RESPONSABLE = "RESPONSABLE";
    private static final String PILOTO = "PILOTO";
    private static final String POSITION = "position";

    public static final List<String> AVAILABLE_POSITIONS =
            List.of(RESPONSABLE, "SOCORRISTA", GRADUADO, FORMACION, RADIOPERADOR, PILOTO);
    private final CalloutReadRepository repository;
    private final CalloutCommandRepository commands;
    private final CalloutEligibilityRepository eligibility;
    private final CalloutResponsibleRepository responsible;
    private final EnrollmentRepository enrollments;
    private final CalloutFacts facts;
    private final ExecutionContext context;
    private final NotificationPublisher notifications;

    public CalloutWorkflow(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            ExecutionContext context,
            NotificationPublisher notifications) {
        this(repository, repository, repository, repository, enrollments, context, notifications);
    }

    public CalloutWorkflow(
            CalloutReadRepository repository,
            CalloutCommandRepository commands,
            CalloutEligibilityRepository eligibility,
            CalloutResponsibleRepository responsible,
            EnrollmentRepository enrollments,
            ExecutionContext context,
            NotificationPublisher notifications) {
        this(
                new Capabilities(repository, commands, eligibility, responsible, enrollments),
                eligibility,
                context,
                notifications);
    }

    private record Capabilities(
            CalloutReadRepository reads,
            CalloutCommandRepository commands,
            CalloutEligibilityRepository eligibility,
            CalloutResponsibleRepository responsible,
            EnrollmentRepository enrollments) {}

    private CalloutWorkflow(
            Capabilities capabilities,
            CalloutFacts facts,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = capabilities.reads();
        this.commands = capabilities.commands();
        this.eligibility = capabilities.eligibility();
        this.responsible = capabilities.responsible();
        this.enrollments = capabilities.enrollments();
        this.facts = facts;
        this.context = context;
        this.notifications = notifications;
    }

    /** Mismas reglas evaluadas sobre lecturas ya cargadas, por ejemplo, por página. */
    public CalloutWorkflow reading(CalloutFacts preloaded) {
        return new CalloutWorkflow(
                new Capabilities(repository, commands, eligibility, responsible, enrollments),
                preloaded,
                context,
                notifications);
    }

    public CalloutWorkflow readingFor(List<CalloutView> callouts) {
        return reading(PreloadedCalloutFacts.load(eligibility, callouts));
    }

    public CalloutView locked(UUID id) {
        return repository.snapshot(id, true);
    }

    public Callout model(CalloutView c) {
        return new Callout(
                c.id(),
                new ServiceWindow(c.startAt(), c.endAt(), c.deadline()),
                c.kind(),
                CalloutStatus.parse(c.status()),
                c.responsibleId(),
                c.openedAt(),
                c.closedAt(),
                new TeamCapacity(
                        total(c),
                        capacity(c, GRADUADO),
                        capacity(c, RADIOPERADOR),
                        capacity(c, PILOTO)),
                facts.members(c.id()));
    }

    public boolean canEdit(CalloutView c) {
        return chief()
                || actor().graduated()
                        && actor().role().equals("VOLUNTARIO")
                        && actor().id().equals(c.responsibleId())
                        && facts.members(c.id()).stream()
                                .anyMatch(
                                        m ->
                                                m.volunteer().equals(actor().id())
                                                        && m.position().equals(RESPONSABLE));
    }

    public boolean canOperate(CalloutView c) {
        return canEdit(c);
    }

    public void editPermission(CalloutView c) {
        require(
                canEdit(c),
                "Solo jefatura o el responsable graduado asignado pueden gestionar esta convocatoria.");
    }

    public void operationPermission(CalloutView c) {
        require(canOperate(c), "Solo jefatura o el encargado asignado pueden operar el servicio.");
    }

    public void teamPermission(CalloutView c) {
        require(canEdit(c), "No puedes consultar este equipo.");
    }

    public int capacity(CalloutView c, String p) {
        return switch (p) {
            case RESPONSABLE -> "SERVICIO".equals(c.kind()) ? 1 : 0;
            case "SOCORRISTA", FORMACION -> total(c);
            case GRADUADO -> c.graduateSlots();
            case RADIOPERADOR -> c.radioSlots();
            case PILOTO -> c.pilotSlots();
            default -> 0;
        };
    }

    public int total(CalloutView c) {
        if (c.totalVolunteers() != null) return c.totalVolunteers();
        return c.socorristaSlots()
                + c.graduateSlots()
                + c.traineeSlots()
                + c.radioSlots()
                + c.pilotSlots()
                + (int)
                        facts.members(c.id()).stream()
                                .filter(m -> m.position().equals(RESPONSABLE))
                                .count();
    }

    public record PositionCount(String position, int required, int filled) {}

    public List<PositionCount> positions(CalloutView c) {
        var n = model(c).counts(null);
        return List.of(
                new PositionCount("TOTAL", total(c), n[0]),
                new PositionCount(GRADUADO, capacity(c, GRADUADO), n[1]),
                new PositionCount(RADIOPERADOR, capacity(c, RADIOPERADOR), n[2]),
                new PositionCount(PILOTO, capacity(c, PILOTO), n[3]));
    }

    public boolean fits(CalloutView c) {
        return model(c).fits();
    }

    public boolean fits(CalloutView c, TeamCapacity capacity) {
        return new Callout(
                        c.id(),
                        new ServiceWindow(c.startAt(), c.endAt(), c.deadline()),
                        c.kind(),
                        CalloutStatus.parse(c.status()),
                        c.responsibleId(),
                        c.openedAt(),
                        c.closedAt(),
                        capacity,
                        facts.members(c.id()))
                .fits();
    }

    public boolean canAdmit(CalloutView c, UUID user, String position, UUID replacing) {
        return model(c).canAdmit(facts.participant(user).graduated(), position, replacing);
    }

    public boolean complete(CalloutView c) {
        return model(c).complete();
    }

    public boolean qualified(CalloutView c, UUID user, String p) {
        return AVAILABLE_POSITIONS.contains(p)
                && (Set.of(GRADUADO, FORMACION).contains(p) || capacity(c, p) > 0)
                && facts.participant(user).qualified(p)
                && facts.annualEligible(user, c.startAt().getYear());
    }

    public boolean overlap(CalloutView c, UUID user) {
        return eligibility.overlaps(c.id(), user, c.startAt(), c.endAt());
    }

    public boolean overlap(CalloutView c, UUID user, ServiceWindow window) {
        return eligibility.overlaps(c.id(), user, window.start(), window.end());
    }

    public boolean compatible(CalloutView c, UUID user) {
        return !overlap(c, user)
                && AVAILABLE_POSITIONS.stream()
                        .filter(p -> !p.equals(RESPONSABLE))
                        .anyMatch(p -> qualified(c, user, p));
    }

    public void synchronize(CalloutView c) {
        var current = CalloutStatus.parse(c.status());
        if (!current.isPublished() || c.openedAt() != null) return;
        var next = complete(c) ? CalloutStatus.CERRADA : CalloutStatus.ABIERTA;
        if (next != current) {
            commands.status(c.id(), next);
            announce(c, "Estado del servicio: " + next);
        }
    }

    public void announce(CalloutView c, String message) {
        var recipients = new LinkedHashSet<UUID>();
        for (var e : enrollments.applicants(c.id())) recipients.add(id(e, "volunteer_id"));
        if (c.createdBy() != null) recipients.add(c.createdBy());
        if (c.responsibleId() != null) recipients.add(c.responsibleId());
        for (var user : recipients)
            notifyUser(user, "CONVOCATORIA", c.title() + ": " + message, "/callouts/" + c.id());
    }

    public void cancel(CalloutView c, String reason) {
        commands.cancel(c.id(), reason);
        announce(c, "Cancelada. " + reason);
    }

    public void assignResponsible(CalloutView c) {
        UUID next =
                eligibility.members(c.id()).stream()
                        .filter(m -> m.position().equals(RESPONSABLE))
                        .map(Callout.Member::volunteer)
                        .findFirst()
                        .orElse(null);
        responsible.synchronizeResponsible(c.id(), c.responsibleId(), next, actor().id(), now());
    }

    public void lockCommitments(UUID user) {
        for (var id : enrollments.commitments(user)) locked(id);
    }

    public Set<Integer> commitmentYears(UUID user, LocalDateTime from) {
        return enrollments.confirmedServiceYears(user, from);
    }

    public void reevaluate(UUID user) {
        for (var entry : enrollments.commitments(user)) {
            var c = locked(entry);
            if (!c.startAt().isAfter(now())) continue;
            for (var e : enrollments.activeForUser(entry, user))
                if (!qualified(c, user, text(e, POSITION)))
                    enrollments.cancelIneligible(id(e, "id"));
            assignResponsible(c);
            synchronize(c);
        }
    }
}
