package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDateTime;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.CalloutAction;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;

public interface CalloutCommandRepository {
    void create(UUID id, ServicesUseCases.Callout request, UUID creator, String code);

    void edit(UUID id, ServicesUseCases.Callout request, String code);

    void status(UUID id, CalloutStatus status);

    void cancel(UUID id, String reason);

    void operation(UUID id, CalloutAction action, String observations, LocalDateTime at);
}
