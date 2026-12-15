package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Planificación, códigos y publicación; se ejecuta dentro de la transacción del caso de uso. */
final class CalloutPlanning extends UseCaseSupport {
    private static final String STATUS = "status";
    private static final String VOLUNTEER_ID = "volunteer_id";
    private final CalloutCommandRepository commands;
    private final CalloutEligibilityRepository eligibility;
    private final ServiceCodeRepository codes;
    private final EnrollmentRepository enrollments;
    private final CalloutWorkflow workflow;

    CalloutPlanning(
            ServicesUseCases.Ports ports,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.commands = ports.commands();
        this.eligibility = ports.eligibility();
        this.codes = ports.codes();
        this.enrollments = enrollments;
        this.workflow = workflow;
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
                            category, created, codes.nextCodeSequence(category, created.getYear()));
        } while (codes.codeReserved(generated.value()));
        return generated;
    }

    Map<String, UUID> create(ServicesUseCases.Callout r) {
        require(chief(), "No puedes crear convocatorias.");
        r.window().validatePlanning(now());
        UUID id = UUID.randomUUID();
        var generated = reserveCode(r.category());
        commands.create(id, r, actor().id(), generated.value());
        codes.generatedCode(id, generated);
        codes.recordCode(id, generated.value(), r.serviceType(), actor().id());
        return Map.of("id", id);
    }

    void edit(UUID id, ServicesUseCases.Callout r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        r.window().validatePlanning(now());
        valid(
                CalloutStatus.parse(c.status()).canEditBeforeOpening() && c.openedAt() == null,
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
                    r.kind().equals(c.kind()),
                    "Con participantes no se cambia el tipo de convocatoria.");
        if (!r.window().start().equals(c.startAt()) || !r.window().end().equals(c.endAt())) {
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
                        !workflow.overlap(c, id(e, VOLUNTEER_ID), r.window()),
                        "El nuevo horario se cruza con otro servicio de un participante.");
            }
        }
        valid(
                workflow.fits(c, r.capacity()),
                "Los nuevos cupos no admiten al equipo inscrito o dejan sin espacio las funciones y los graduados requeridos.");
        valid(
                r.code() == null || Objects.equals(code(r.code()), c.serviceCode()),
                "El código asignado es inmutable.");
        valid(
                c.serviceCategory() == null || r.category().equals(c.serviceCategory()),
                "La categoría del código se fija al crear la convocatoria.");
        String storedCode = c.serviceCode();
        if (storedCode == null && chief()) {
            var generated = reserveCode(r.category());
            storedCode = generated.value();
            codes.generatedCode(id, generated);
            codes.recordCode(id, storedCode, r.serviceType(), actor().id());
        }
        commands.edit(id, r, storedCode);
        workflow.synchronize(workflow.locked(id));
        workflow.announce(
                c,
                "Datos actualizados: revisa horario, lugar y requisitos. "
                        + r.location()
                        + " · "
                        + r.window().start());
    }

    void status(UUID id, ServicesUseCases.Status r) {
        var c = workflow.locked(id);
        workflow.editPermission(c);
        valid(c.startAt().isAfter(now()) && c.openedAt() == null, "La convocatoria ya comenzó.");
        if (r.status() == CalloutStatus.ABIERTA) {
            valid(c.serviceCode() != null, "Jefatura debe asignar un código antes de publicar.");
            valid(
                    CalloutStatus.parse(c.status()) == CalloutStatus.BORRADOR
                            && c.deadline().isAfter(now()),
                    "Solo se publica un borrador con plazo vigente.");
            commands.status(id, CalloutStatus.ABIERTA);
            c = workflow.locked(id);
            workflow.synchronize(c);
            for (var user : eligibility.activeUsers())
                if (workflow.compatible(c, user))
                    notifyUser(
                            user,
                            "CONVOCATORIA",
                            "Nueva convocatoria: " + c.title(),
                            "/callouts/" + id);
        } else {
            valid(
                    r.status() == CalloutStatus.CANCELADA
                            && CalloutStatus.parse(c.status()).canEditBeforeOpening(),
                    "Transición no permitida.");
            workflow.cancel(c, "Cancelación por el coordinador o jefatura.");
        }
    }

    List<Map<String, Object>> codes() {
        require(chief(), "Solo jefatura consulta el historial de códigos.");
        return codes.codes();
    }
}
