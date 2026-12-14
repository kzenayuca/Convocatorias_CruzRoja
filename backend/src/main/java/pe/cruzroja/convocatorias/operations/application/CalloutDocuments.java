package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.Document;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.application.NotificationPublisher;
import pe.cruzroja.convocatorias.shared.application.UseCaseSupport;

/** Genera documentos derivados de la programación de convocatorias. */
public class CalloutDocuments extends UseCaseSupport {
    private final CalloutReadRepository repository;
    private final CalloutPresentation presentation;
    private final CalloutWorkflow workflow;
    private final EnrollmentRepository enrollments;

    public CalloutDocuments(
            CalloutReadRepository repository,
            CalloutPresentation presentation,
            CalloutWorkflow workflow,
            EnrollmentRepository enrollments,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = repository;
        this.presentation = presentation;
        this.workflow = workflow;
        this.enrollments = enrollments;
    }

    public List<CalloutDetails> schedule(LocalDate date) {
        return repository.schedule(date, chief() ? null : actor().id()).stream()
                .map(presentation::present)
                .toList();
    }

    public Document schedulePdf(LocalDate date) {
        require(chief(), "Solo jefatura puede descargar la programación en PDF.");
        var lines = new ArrayList<String>();
        for (var detail : schedule(date)) {
            var callout = detail.callout();
            lines.add(
                    Objects.toString(callout.serviceCode(), "Sin código")
                            + " - "
                            + callout.title());
            lines.add(callout.serviceType() + " | " + callout.startAt() + " a " + callout.endAt());
            lines.add(
                    "Lugar: "
                            + callout.location()
                            + " | Responsable: "
                            + Objects.toString(callout.responsibleName(), "Sin asignar"));
            lines.add("Cobertura: " + detail.coverage() + " | Ejecución: " + detail.execution());
            lines.add(
                    "Total de voluntarios: "
                            + workflow.total(callout)
                            + " | Mínimo de graduados dentro del total: "
                            + callout.graduateSlots());
            workflow.teamPermission(repository.snapshot(callout.id(), false));
            for (var enrollment : enrollments.applicants(callout.id())) {
                lines.add(
                        enrollment.get("position")
                                + ": "
                                + enrollment.get("name")
                                + " "
                                + enrollment.get("surnames")
                                + " - "
                                + enrollment.get("status"));
            }
            lines.add("");
        }
        if (lines.isEmpty()) lines.add("No hay servicios para esta fecha.");
        return new Document(
                "programacion-" + date + ".pdf", "Programación general - " + date, lines);
    }
}
