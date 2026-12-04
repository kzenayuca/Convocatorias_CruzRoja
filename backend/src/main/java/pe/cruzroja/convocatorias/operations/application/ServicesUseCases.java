package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.*;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

public class ServicesUseCases extends UseCaseSupport {
    private final CalloutRepository repository;
    private final EnrollmentRepository enrollments;
    private final ServiceMaintenance maintenance;
    private final CalloutWorkflow workflow;
    private final MonthlyLedger ledger;
    private final ImageInspector images;
    private final EnrollmentUseCases registration;
    private final ResponsibleManagement responsibleManagement;
    private final CalloutPresentation presentation;
    private final CalloutDocuments documents;

    public ServicesUseCases(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            ServiceMaintenance maintenance,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ImageInspector images,
            ExecutionContext context,
            NotificationPublisher notifications) {
        this(
                repository,
                enrollments,
                maintenance,
                workflow,
                ledger,
                images,
                new EnrollmentUseCases(
                        repository, enrollments, workflow, context, notifications),
                new ResponsibleManagement(
                        repository, enrollments, workflow, ledger, context, notifications),
                new CalloutPresentation(repository, enrollments, workflow, context),
                new CalloutDocuments(
                        repository,
                        maintenance,
                        new CalloutPresentation(repository, enrollments, workflow, context),
                        workflow,
                        enrollments,
                        context,
                        notifications),
                context,
                notifications);
    }

    public ServicesUseCases(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            ServiceMaintenance maintenance,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ImageInspector images,
            EnrollmentUseCases registration,
            ResponsibleManagement responsibleManagement,
            CalloutPresentation presentation,
            CalloutDocuments documents,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = repository;
        this.enrollments = enrollments;
        this.maintenance = maintenance;
        this.workflow = workflow;
        this.ledger = ledger;
        this.images = images;
        this.registration = registration;
        this.responsibleManagement = responsibleManagement;
        this.presentation = presentation;
        this.documents = documents;
    }

    public record Callout(
            String title,
            String description,
            LocalDateTime start,
            LocalDateTime end,
            LocalDateTime deadline,
            String location,
            String requirements,
            Integer totalVolunteers,
            int radioSlots,
            int pilotSlots,
            String kind,
            String area,
            String code,
            String serviceType,
            int graduateSlots,
            String category) {
        public Callout(
                String title,
                String description,
                LocalDateTime start,
                LocalDateTime end,
                LocalDateTime deadline,
                String location,
                String requirements,
                Integer totalVolunteers,
                int radioSlots,
                int pilotSlots,
                String kind,
                String area,
                String code,
                String serviceType,
                int graduateSlots) {
            this(
                    title,
                    description,
                    start,
                    end,
                    deadline,
                    location,
                    requirements,
                    totalVolunteers,
                    radioSlots,
                    pilotSlots,
                    kind,
                    area,
                    code,
                    serviceType,
                    graduateSlots,
                    "I");
        }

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
            valid(
                    totalVolunteers != null && totalVolunteers >= 1 && totalVolunteers <= 10000,
                    "Total no válido.");
            new TeamCapacity(totalVolunteers, graduateSlots, radioSlots, pilotSlots);
            valid(
                    radioSlots <= 1 && pilotSlots <= 1,
                    "Solo se admite un piloto y un radioperador.");
            new ServiceWindow(start, end, deadline);
            valid(Set.of("SERVICIO", "INGRESO").contains(kind), "Tipo no válido.");
            valid(
                    kind.equals("SERVICIO") || radioSlots == 0 && pilotSlots == 0,
                    "El ingreso no requiere radioperador ni piloto.");
        }
    }

    public record Status(String status) {
        public Status {
            required(status, 30, "Estado");
        }
    }

    public record Review(boolean approved, String comment) {
        public Review {
            required(comment, 2000, "Motivo");
        }
    }

    public record Reason(String reason) {
        public Reason {
            required(reason, 2000, "Motivo");
        }
    }

    public record Operation(String action, String observations) {
        public Operation {
            required(action, 30, "Acción");
            required(observations, 3000, "Observaciones");
        }
    }

    public List<Map<String, Object>> callouts(boolean history) {
        maintenance.refresh();
        return repository.views().stream()
                .filter(
                        c -> {
                            if (history != !time(c, "end_at").isAfter(now())) return false;
                            if (workflow.canEdit(c)) return true;
                            if (history) return repository.attended(id(c, "id"), actor().id());
                            return Set.of("ABIERTA", "CERRADA").contains(c.get("status"))
                                    && workflow.compatible(c, actor().id());
                        })
                .map(presentation::present)
                .toList();
    }

    public Map<String, Object> detail(UUID id) {
        maintenance.refresh();
        var c = repository.view(id);
        boolean own = !enrollments.byUser(id, actor().id(), false).isEmpty();
        require(
                workflow.canEdit(c)
                        || own
                        || (!time(c, "end_at").isAfter(now())
                                ? repository.attended(id, actor().id())
                                : Set.of("ABIERTA", "CERRADA").contains(c.get("status"))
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

    public Map<String, UUID> create(Callout r) {
        require(chief(), "No puedes crear convocatorias.");
        new ServiceWindow(r.start(), r.end(), r.deadline()).validatePlanning(now());
        UUID id = UUID.randomUUID();
        var generated = reserveCode(r.category());
        repository.create(id, r, actor().id(), generated.value());
        repository.generatedCode(id, generated);
        repository.recordCode(id, generated.value(), r.serviceType(), actor().id());
        return Map.of("id", id);
    }

    public void edit(UUID id, Callout r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        new ServiceWindow(r.start(), r.end(), r.deadline()).validatePlanning(now());
        valid(
                Set.of("BORRADOR", "ABIERTA", "CERRADA").contains(c.get("status"))
                        && c.get("opened_at") == null,
                "No se edita un servicio iniciado, cancelado o finalizado.");
        var team = enrollments.applicants(id);
        boolean participants =
                team.stream()
                        .anyMatch(
                                e ->
                                        Set.of("CONFIRMADA", "PENDIENTE_REEMPLAZO")
                                                .contains(e.get("status")));
        if (participants)
            valid(
                    r.kind().equals(c.get("kind")),
                    "Con participantes no se cambia el tipo de convocatoria.");
        if (!r.start().equals(time(c, "start_at")) || !r.end().equals(time(c, "end_at"))) {
            var proposed = new HashMap<>(c);
            proposed.put("start_at", r.start());
            proposed.put("end_at", r.end());
            for (var e :
                    team.stream()
                            .filter(e -> "CONFIRMADA".equals(e.get("status")))
                            .sorted(Comparator.comparing(e -> id(e, "volunteer_id")))
                            .toList()) {
                enrollments.lockVolunteer(id(e, "volunteer_id"));
                valid(
                        !workflow.overlap(proposed, id(e, "volunteer_id")),
                        "El nuevo horario se cruza con otro servicio de un participante.");
            }
        }
        var proposed = new HashMap<>(c);
        proposed.put("total_volunteers", r.totalVolunteers());
        proposed.put("graduate_slots", r.graduateSlots());
        proposed.put("radio_slots", r.radioSlots());
        proposed.put("pilot_slots", r.pilotSlots());
        valid(
                workflow.fits(proposed),
                "Los nuevos cupos no admiten al equipo inscrito o dejan sin espacio las funciones y los graduados requeridos.");
        valid(
                r.code() == null || Objects.equals(code(r.code()), c.get("service_code")),
                "El código asignado es inmutable.");
        valid(
                c.get("service_category") == null || r.category().equals(c.get("service_category")),
                "La categoría del código se fija al crear la convocatoria.");
        String storedCode = (String) c.get("service_code");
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
                        + r.start());
    }

    public void status(UUID id, Status r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        valid(
                time(c, "start_at").isAfter(now()) && c.get("opened_at") == null,
                "La convocatoria ya comenzó.");
        if (r.status().equals("ABIERTA")) {
            valid(
                    c.get("service_code") != null,
                    "Jefatura debe asignar un código antes de publicar.");
            valid(
                    text(c, "status").equals("BORRADOR") && time(c, "deadline").isAfter(now()),
                    "Solo se publica un borrador con plazo vigente.");
            repository.status(id, "ABIERTA");
            c.put("status", "ABIERTA");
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
                    r.status().equals("CANCELADA")
                            && Set.of("BORRADOR", "ABIERTA", "CERRADA").contains(c.get("status")),
                    "Transición no permitida.");
            workflow.cancel(c, "Cancelación por el coordinador o jefatura.");
        }
    }

    public void enroll(UUID id, EnrollmentUseCases.EnrollmentRequest r) {
        registration.enroll(id, r);
    }

    public void assign(UUID id, EnrollmentUseCases.Assignment r) {
        registration.assign(id, r);
    }

    public List<Map<String, Object>> assignmentCandidates(UUID id, String position) {
        return registration.candidates(id, position);
    }

    public List<Map<String, Object>> mine() {
        maintenance.refresh();
        return enrollments.mine(actor().id());
    }

    public List<Map<String, Object>> applicants(UUID id) {
        maintenance.refresh();
        workflow.teamPermission(repository.snapshot(id, false));
        var rows = enrollments.applicants(id);
        if (!chief()) for (var row : rows) row.remove("cancellation_reason");
        return rows;
    }

    public void review(UUID id, Review r) {
        var initial = enrollments.find(id, false);
        var c = workflow.locked(id(initial, "callout_id"));
        var e = enrollments.find(id, true);
        valid(
                time(c, "start_at").isAfter(now())
                        && Set.of("ABIERTA", "CERRADA").contains(c.get("status")),
                "El servicio no admite revisiones de inscripción.");
        if (text(e, "status").equals("PENDIENTE_REEMPLAZO")) {
            require(chief(), "Solo Jefatura puede resolver un reemplazo.");
            if (r.approved()) {
                var target = enrollments.find(id(e, "replacement_for"), true);
                valid(
                        text(target, "status").equals("CONFIRMADA")
                                && target.get("cancellation_requested_at") != null,
                        "La plaza original ya no está disponible para reemplazo.");
                enrollments.lockVolunteer(id(e, "volunteer_id"));
                valid(
                        workflow.qualified(c, id(e, "volunteer_id"), text(e, "position"))
                                && !workflow.overlap(c, id(e, "volunteer_id")),
                        "El reemplazo ya no cumple los requisitos o tiene un cruce.");
                valid(
                        workflow.canAdmit(
                                c,
                                id(e, "volunteer_id"),
                                text(e, "position"),
                                id(target, "volunteer_id")),
                        "El reemplazo no conserva el mínimo de graduados o los cupos reservados.");
                enrollments.cancelReplaced(id(target, "id"));
                notifyUser(
                        id(target, "volunteer_id"),
                        "INSCRIPCION",
                        "Cancelación aceptada con reemplazo. No se generará inasistencia.",
                        "/services?enrollment=" + target.get("id"));
            }
        } else {
            require(
                    chief(),
                    "Solo jefatura puede anular una inscripción aceptada automáticamente.");
            valid(
                    !r.approved() && text(e, "status").equals("CONFIRMADA"),
                    "La inscripción ya está aceptada o resuelta.");
        }
        enrollments.review(id, r.approved(), r.comment(), now());
        workflow.assignResponsible(c);
        workflow.synchronize(c);
        notifyUser(
                id(e, "volunteer_id"),
                "INSCRIPCION",
                c.get("title")
                        + ": "
                        + (r.approved() ? "ACEPTADA" : "RECHAZADA")
                        + ". "
                        + r.comment(),
                "/services?enrollment=" + id);
    }

    public void operation(UUID id, Operation r) {
        var c = workflow.locked(id);
        workflow.operationPermission(c);
        workflow.model(c).requireOperation(r.action(), now());
        repository.operation(id, r.action(), r.observations(), now());
    }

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

    public void responsible(UUID id, ResponsibleManagement.Responsible r) {
        responsibleManagement.assign(id, r);
    }

    public void changeResponsible(
            UUID id, ResponsibleManagement.ResponsibleChange r) {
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
