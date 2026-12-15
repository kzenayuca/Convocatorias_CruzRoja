package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.*;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

public class ServicesUseCases extends UseCaseSupport {
    private static final String REASON_LABEL = "Motivo";
    private static final String STATUS = "status";
    private static final String VOLUNTEER_ID = "volunteer_id";

    private final CalloutReadRepository repository;
    private final CalloutCommandRepository commands;
    private final CalloutPlanning planning;
    private final CalloutPhotoRepository photos;
    private final EnrollmentRepository enrollments;
    private final CalloutWorkflow workflow;
    private final ImageInspector images;
    private final EnrollmentUseCases registration;
    private final ResponsibleManagement responsibleManagement;
    private final CalloutPresentation presentation;
    private final CalloutDocuments documents;

    public ServicesUseCases(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ImageInspector images,
            UseCaseEnvironment environment) {
        this(
                new Ports(repository, repository, repository, repository, repository),
                enrollments,
                workflow,
                images,
                collaborators(repository, enrollments, workflow, ledger, environment),
                environment);
    }

    public record Collaborators(
            EnrollmentUseCases registration,
            ResponsibleManagement responsibleManagement,
            CalloutPresentation presentation,
            CalloutDocuments documents) {}

    public record Ports(
            CalloutReadRepository reads,
            CalloutCommandRepository commands,
            CalloutEligibilityRepository eligibility,
            ServiceCodeRepository codes,
            CalloutPhotoRepository photos) {}

    public ServicesUseCases(
            Ports ports,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            ImageInspector images,
            Collaborators collaborators,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.repository = ports.reads();
        this.commands = ports.commands();
        this.planning = new CalloutPlanning(ports, enrollments, workflow, environment);
        this.photos = ports.photos();
        this.enrollments = enrollments;
        this.workflow = workflow;
        this.images = images;
        this.registration = collaborators.registration();
        this.responsibleManagement = collaborators.responsibleManagement();
        this.presentation = collaborators.presentation();
        this.documents = collaborators.documents();
    }

    private static Collaborators collaborators(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            UseCaseEnvironment environment) {
        var context = environment.context();
        var notifications = environment.notifications();
        var presentation = new CalloutPresentation(repository, enrollments, workflow, context);
        return new Collaborators(
                new EnrollmentUseCases(repository, enrollments, workflow, context, notifications),
                new ResponsibleManagement(
                        repository, enrollments, workflow, ledger, context, notifications),
                presentation,
                new CalloutDocuments(
                        repository, presentation, workflow, enrollments, context, notifications));
    }

    public record Callout(
            String title,
            String description,
            ServiceWindow window,
            String location,
            String requirements,
            TeamCapacity capacity,
            String kind,
            String area,
            String code,
            String serviceType,
            String category) {
        public Callout {
            category = category == null ? "I" : category;
            ServiceCategory.parse(category);
            required(title, 150, "Título");
            required(description, 5000, "Descripción");
            required(location, 200, "Lugar");
            required(requirements, 5000, "Requisitos");
            required(kind, 30, "Tipo");
            required(area, 120, "Área");
            required(serviceType, 100, "Tipo de servicio");
            valid(code == null || code.length() <= 40, "Código demasiado largo.");
            valid(window != null, "Horario no válido.");
            valid(capacity != null, "Capacidad no válida.");
            valid(Set.of("SERVICIO", "INGRESO").contains(kind), "Tipo no válido.");
            valid(
                    kind.equals("SERVICIO") || capacity.radio() == 0 && capacity.pilots() == 0,
                    "El ingreso no requiere radioperador ni piloto.");
        }
    }

    public record Responsible(UUID userId) {}

    public record ResponsibleChange(UUID expectedResponsibleId, UUID userId, String reason) {
        public ResponsibleChange {
            valid(expectedResponsibleId != null, "Indica el responsable actual.");
            required(reason, 2000, REASON_LABEL);
        }
    }

    public record Status(CalloutStatus status) {}

    public record Review(boolean approved, String comment) {
        public Review {
            required(comment, 2000, REASON_LABEL);
        }
    }

    public record Reason(String reason) {
        public Reason {
            required(reason, 2000, REASON_LABEL);
        }
    }

    public record Operation(CalloutAction action, String observations) {
        public Operation {
            required(observations, 3000, "Observaciones");
        }
    }

    /** Parámetros del listado recibidos del cliente; la visibilidad la decide el caso de uso. */
    public record CalloutSearch(
            boolean history, String search, Set<CalloutStatus> statuses, int page, int size) {}

    /**
     * Lista una página de convocatorias. Historial, visibilidad y búsqueda se filtran en SQL antes
     * de paginar, con las mismas reglas de {@link CalloutWorkflow#canEdit}, {@code attended} y
     * {@link CalloutWorkflow#compatible}; la presentación carga sus datos por lote.
     */
    public CalloutPage<CalloutDetails> callouts(CalloutSearch search) {
        return presentation.page(search);
    }

    public CalloutDetails detail(UUID id) {
        var c = repository.view(id);
        boolean own = !enrollments.byUser(id, actor().id(), false).isEmpty();
        require(
                workflow.canEdit(c)
                        || own
                        || (!c.endAt().isAfter(now())
                                ? repository.attended(id, actor().id())
                                : CalloutStatus.parse(c.status()).isPublished()
                                        && workflow.compatible(c, actor().id())),
                "No tienes acceso a esta convocatoria.");
        return presentation.present(c);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public Map<String, UUID> create(Callout r) {
        return planning.create(r);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void edit(UUID id, Callout r) {
        planning.edit(id, r);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void status(UUID id, Status r) {
        planning.status(id, r);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void enroll(UUID id, EnrollmentUseCases.EnrollmentRequest r) {
        registration.enroll(id, r);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void assign(UUID id, EnrollmentUseCases.Assignment r) {
        registration.assign(id, r);
    }

    public List<Map<String, Object>> assignmentCandidates(UUID id, String position) {
        return registration.candidates(id, position);
    }

    public List<Map<String, Object>> mine() {
        return enrollments.mine(actor().id());
    }

    public List<Map<String, Object>> applicants(UUID id) {
        workflow.teamPermission(repository.snapshot(id, false));
        var rows = enrollments.applicants(id);
        if (!chief()) for (var row : rows) row.remove("cancellation_reason");
        return rows;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void review(UUID id, Review r) {
        var initial = enrollments.find(id, false);
        var c = workflow.locked(id(initial, "callout_id"));
        var e = enrollments.find(id, true);
        valid(
                c.startAt().isAfter(now()) && CalloutStatus.parse(c.status()).isPublished(),
                "El servicio no admite revisiones de inscripción.");
        if (EnrollmentStatus.valueOf(text(e, STATUS)) == EnrollmentStatus.PENDIENTE_REEMPLAZO) {
            require(chief(), "Solo Jefatura puede resolver un reemplazo.");
            if (r.approved()) {
                var target = enrollments.find(id(e, "replacement_for"), true);
                valid(
                        EnrollmentStatus.valueOf(text(target, STATUS))
                                        == EnrollmentStatus.CONFIRMADA
                                && target.get("cancellation_requested_at") != null,
                        "La plaza original ya no está disponible para reemplazo.");
                enrollments.lockVolunteer(id(e, VOLUNTEER_ID));
                valid(
                        workflow.qualified(c, id(e, VOLUNTEER_ID), text(e, "position"))
                                && !workflow.overlap(c, id(e, VOLUNTEER_ID)),
                        "El reemplazo ya no cumple los requisitos o tiene un cruce.");
                valid(
                        workflow.canAdmit(
                                c,
                                id(e, VOLUNTEER_ID),
                                text(e, "position"),
                                id(target, VOLUNTEER_ID)),
                        "El reemplazo no conserva el mínimo de graduados o los cupos reservados.");
                enrollments.cancelReplaced(id(target, "id"));
                notifyUser(
                        id(target, VOLUNTEER_ID),
                        "INSCRIPCION",
                        "Cancelación aceptada con reemplazo. No se generará inasistencia.",
                        "/services?enrollment=" + target.get("id"));
            }
        } else {
            require(
                    chief(),
                    "Solo jefatura puede anular una inscripción aceptada automáticamente.");
            valid(
                    !r.approved()
                            && EnrollmentStatus.valueOf(text(e, STATUS))
                                    == EnrollmentStatus.CONFIRMADA,
                    "La inscripción ya está aceptada o resuelta.");
        }
        enrollments.review(id, r.approved(), r.comment(), now());
        workflow.assignResponsible(c);
        workflow.synchronize(c);
        notifyUser(
                id(e, VOLUNTEER_ID),
                "INSCRIPCION",
                c.title() + ": " + (r.approved() ? "ACEPTADA" : "RECHAZADA") + ". " + r.comment(),
                "/services?enrollment=" + id);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void operation(UUID id, Operation r) {
        var c = workflow.locked(id);
        workflow.operationPermission(c);
        workflow.model(c).requireOperation(r.action(), now());
        commands.operation(id, r.action(), r.observations(), now());
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void photo(UUID id, byte[] bytes) {
        var c = workflow.locked(id);
        workflow.operationPermission(c);
        valid(
                bytes != null && bytes.length <= 10 * 1024 * 1024,
                "La foto debe pesar como máximo 10 MB.");
        String type = images.validate(bytes);
        photos.photo(id, bytes, type, actor().id(), now());
    }

    public CalloutRepository.TeamPhoto photo(UUID id) {
        detail(id);
        return photos.photo(id);
    }

    public List<Map<String, Object>> codes() {
        return planning.codes();
    }

    public List<Map<String, Object>> responsibleCandidates(UUID id) {
        return responsibleManagement.candidates(id);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void responsible(UUID id, ResponsibleManagement.Responsible r) {
        responsibleManagement.assign(id, r);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void changeResponsible(UUID id, ResponsibleManagement.ResponsibleChange r) {
        responsibleManagement.change(id, r);
    }

    public List<Map<String, Object>> responsibleHistory(UUID id) {
        return responsibleManagement.history(id);
    }

    public List<CalloutDetails> schedule(LocalDate date) {
        return documents.schedule(date);
    }

    public Document schedulePdf(LocalDate date) {
        return documents.schedulePdf(date);
    }

    public List<Map<String, Object>> myPhotos() {
        return photos.photos(actor().id());
    }
}
