package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.*;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

public class ServicesUseCases extends UseCaseSupport {
    private static final String REASON_LABEL = "Motivo";
    private static final String END_AT = "end_at";
    private static final String STATUS = "status";
    private static final String START_AT = "start_at";
    private static final String VOLUNTEER_ID = "volunteer_id";
    private static final String SERVICE_CODE = "service_code";

    private final CalloutRepository repository;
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
                repository,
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

    public ServicesUseCases(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            ImageInspector images,
            Collaborators collaborators,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.repository = repository;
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
    public CalloutPage callouts(CalloutSearch search) {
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
        return page.withItems(presentation.presentAll(page.items()));
    }

    public Map<String, Object> detail(UUID id) {
        var c = repository.view(id);
        boolean own = !enrollments.byUser(id, actor().id(), false).isEmpty();
        require(
                workflow.canEdit(c)
                        || own
                        || (!time(c, END_AT).isAfter(now())
                                ? repository.attended(id, actor().id())
                                : CalloutStatus.parse(text(c, STATUS)).isPublished()
                                        && workflow.compatible(c, actor().id())),
                "No tienes acceso a esta convocatoria.");
        return presentation.present(c);
    }

    private String code(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private ServiceCode reserveCode(String category) {
        var created = now();
        ServiceCode generated;
        do {
            generated =
                    new ServiceCode(
                            category,
                            created,
                            repository.nextCodeSequence(category, created.getYear()));
        } while (repository.codeReserved(generated.value()));
        return generated;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public Map<String, UUID> create(Callout r) {
        require(chief(), "No puedes crear convocatorias.");
        r.window().validatePlanning(now());
        UUID id = UUID.randomUUID();
        var generated = reserveCode(r.category());
        repository.create(id, r, actor().id(), generated.value());
        repository.generatedCode(id, generated);
        repository.recordCode(id, generated.value(), r.serviceType(), actor().id());
        return Map.of("id", id);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void edit(UUID id, Callout r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        r.window().validatePlanning(now());
        valid(
                CalloutStatus.parse(text(c, STATUS)).canEditBeforeOpening()
                        && c.get("opened_at") == null,
                "No se edita un servicio iniciado, cancelado o finalizado.");
        var team = enrollments.applicants(id);
        boolean participants =
                team.stream()
                        .anyMatch(
                                e ->
                                        Set.of(
                                                        EnrollmentStatus.CONFIRMADA,
                                                        EnrollmentStatus.PENDIENTE_REEMPLAZO)
                                                .contains(
                                                        EnrollmentStatus.valueOf(text(e, STATUS))));
        if (participants)
            valid(
                    r.kind().equals(c.get("kind")),
                    "Con participantes no se cambia el tipo de convocatoria.");
        if (!r.window().start().equals(time(c, START_AT))
                || !r.window().end().equals(time(c, END_AT))) {
            var proposed = new HashMap<>(c);
            proposed.put(START_AT, r.window().start());
            proposed.put(END_AT, r.window().end());
            for (var e :
                    team.stream()
                            .filter(
                                    e ->
                                            EnrollmentStatus.valueOf(text(e, STATUS))
                                                    == EnrollmentStatus.CONFIRMADA)
                            .sorted(Comparator.comparing(e -> id(e, VOLUNTEER_ID)))
                            .toList()) {
                enrollments.lockVolunteer(id(e, VOLUNTEER_ID));
                valid(
                        !workflow.overlap(proposed, id(e, VOLUNTEER_ID)),
                        "El nuevo horario se cruza con otro servicio de un participante.");
            }
        }
        var proposed = new HashMap<>(c);
        proposed.put("total_volunteers", r.capacity().total());
        proposed.put("graduate_slots", r.capacity().graduates());
        proposed.put("radio_slots", r.capacity().radio());
        proposed.put("pilot_slots", r.capacity().pilots());
        valid(
                workflow.fits(proposed),
                "Los nuevos cupos no admiten al equipo inscrito o dejan sin espacio las funciones y los graduados requeridos.");
        valid(
                r.code() == null || Objects.equals(code(r.code()), c.get(SERVICE_CODE)),
                "El código asignado es inmutable.");
        valid(
                c.get("service_category") == null || r.category().equals(c.get("service_category")),
                "La categoría del código se fija al crear la convocatoria.");
        String storedCode = (String) c.get(SERVICE_CODE);
        if (storedCode == null && chief()) {
            var generated = reserveCode(r.category());
            storedCode = generated.value();
            repository.generatedCode(id, generated);
            repository.recordCode(id, storedCode, r.serviceType(), actor().id());
        }
        repository.edit(id, r, storedCode);
        workflow.synchronize(workflow.locked(id));
        workflow.announce(
                c,
                "Datos actualizados: revisa horario, lugar y requisitos. "
                        + r.location()
                        + " · "
                        + r.window().start());
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void status(UUID id, Status r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        valid(
                time(c, START_AT).isAfter(now()) && c.get("opened_at") == null,
                "La convocatoria ya comenzó.");
        if (r.status() == CalloutStatus.ABIERTA) {
            valid(
                    c.get(SERVICE_CODE) != null,
                    "Jefatura debe asignar un código antes de publicar.");
            valid(
                    CalloutStatus.parse(text(c, STATUS)) == CalloutStatus.BORRADOR
                            && time(c, "deadline").isAfter(now()),
                    "Solo se publica un borrador con plazo vigente.");
            repository.status(id, CalloutStatus.ABIERTA);
            c.put(STATUS, CalloutStatus.ABIERTA.name());
            workflow.synchronize(c);
            for (var user : repository.activeUsers())
                if (workflow.compatible(c, user))
                    notifyUser(
                            user,
                            "CONVOCATORIA",
                            "Nueva convocatoria: " + c.get("title"),
                            "/callouts/" + id);
        } else {
            valid(
                    r.status() == CalloutStatus.CANCELADA
                            && CalloutStatus.parse(text(c, STATUS)).canEditBeforeOpening(),
                    "Transición no permitida.");
            workflow.cancel(c, "Cancelación por el coordinador o jefatura.");
        }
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
                time(c, START_AT).isAfter(now())
                        && CalloutStatus.parse(text(c, STATUS)).isPublished(),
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
                c.get("title")
                        + ": "
                        + (r.approved() ? "ACEPTADA" : "RECHAZADA")
                        + ". "
                        + r.comment(),
                "/services?enrollment=" + id);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void operation(UUID id, Operation r) {
        var c = workflow.locked(id);
        workflow.operationPermission(c);
        workflow.model(c).requireOperation(r.action(), now());
        repository.operation(id, r.action(), r.observations(), now());
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void photo(UUID id, byte[] bytes) {
        var c = workflow.locked(id);
        workflow.operationPermission(c);
        valid(
                bytes != null && bytes.length <= 10 * 1024 * 1024,
                "La foto debe pesar como máximo 10 MB.");
        String type = images.validate(bytes);
        repository.photo(id, bytes, type, actor().id(), now());
    }

    public CalloutRepository.TeamPhoto photo(UUID id) {
        detail(id);
        return repository.photo(id);
    }

    public List<Map<String, Object>> codes() {
        require(chief(), "Solo jefatura consulta el historial de códigos.");
        return repository.codes();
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

    public List<Map<String, Object>> schedule(LocalDate date) {
        return documents.schedule(date);
    }

    public Document schedulePdf(LocalDate date) {
        return documents.schedulePdf(date);
    }

    public List<Map<String, Object>> myPhotos() {
        return repository.photos(actor().id());
    }
}
