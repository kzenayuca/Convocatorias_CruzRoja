package pe.cruzroja.convocatorias.shared.application;

/** Execution identity, clock and outbound notifications shared by an application operation. */
public record UseCaseEnvironment(ExecutionContext context, NotificationPublisher notifications) {}
