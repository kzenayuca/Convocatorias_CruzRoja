package pe.cruzroja.convocatorias.operations.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.util.Map;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.UseCaseEnvironment;

/** Adaptación de fixtures históricos; nunca se usa en el contrato de producción. */
public final class CalloutFixture {
    private static final ObjectMapper MAPPER =
            new ObjectMapper()
                    .findAndRegisterModules()
                    .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    private CalloutFixture() {}

    public static CalloutView from(Map<String, ?> fields) {
        return MAPPER.convertValue(fields, CalloutView.class);
    }

    static ServicesUseCases services(
            CalloutRepository repository,
            EnrollmentRepository enrollments,
            CalloutWorkflow workflow,
            MonthlyLedger ledger,
            ImageInspector images,
            UseCaseEnvironment environment) {
        var context = environment.context();
        var notifications = environment.notifications();
        var presentation = new CalloutPresentation(repository, enrollments, workflow, context);
        return new ServicesUseCases(
                new CalloutServicePorts(repository, repository, repository, repository, repository),
                enrollments,
                workflow,
                images,
                new ServicesUseCases.Collaborators(
                        new EnrollmentUseCases(
                                repository, enrollments, workflow, context, notifications),
                        new ResponsibleManagement(
                                repository, enrollments, workflow, ledger, context, notifications),
                        presentation,
                        new CalloutDocuments(
                                repository,
                                presentation,
                                workflow,
                                enrollments,
                                context,
                                notifications)),
                environment);
    }
}
