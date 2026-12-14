package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CalloutResponsibleRepository {
    List<Map<String, Object>> responsibleCandidates(UUID id);

    void changeResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at, String reason);

    void synchronizeResponsible(UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at);

    List<Map<String, Object>> responsibleHistory(UUID id);
}
