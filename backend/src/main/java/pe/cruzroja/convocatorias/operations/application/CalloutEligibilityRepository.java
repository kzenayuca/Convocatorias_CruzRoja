package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.Participant;

public interface CalloutEligibilityRepository {
    List<Callout.Member> members(UUID id);

    Participant participant(UUID id);

    boolean overlaps(UUID callout, UUID volunteer, LocalDateTime start, LocalDateTime end);

    List<String> replacementPositions(UUID callout);

    List<UUID> activeUsers();

    boolean annualEligible(UUID volunteer, int year);
}
