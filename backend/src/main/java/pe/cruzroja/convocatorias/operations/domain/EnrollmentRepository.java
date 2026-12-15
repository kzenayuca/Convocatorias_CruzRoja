package pe.cruzroja.convocatorias.operations.domain;

import java.time.LocalDateTime;
import java.util.*;

public interface EnrollmentRepository {
    Map<String, Object> find(UUID id, boolean lock);

    List<Map<String, Object>> byUser(UUID callout, UUID user, boolean lock);

    /** Inscripciones propias en varias convocatorias, agrupadas por convocatoria, sin bloqueo. */
    Map<UUID, List<Map<String, Object>>> byUserInCallouts(Collection<UUID> callouts, UUID user);

    void lockVolunteer(UUID user);

    List<Map<String, Object>> candidates(UUID callout);

    List<Map<String, Object>> applicants(UUID callout);

    List<Map<String, Object>> mine(UUID user);

    int pendingReplacements(UUID enrollment);

    boolean replacementRequested(UUID callout, UUID user);

    void save(
            UUID existing,
            UUID user,
            UUID callout,
            String position,
            UUID replacement,
            UUID assignedBy,
            LocalDateTime at);

    void cancellation(UUID id, String reason, LocalDateTime at);

    void clearCancellation(UUID id);

    void cancelReplaced(UUID id);

    void review(UUID id, boolean approved, String comment, LocalDateTime at);

    List<UUID> commitments(UUID user);

    /**
     * Años de los servicios con inscripción confirmada del voluntario que empiezan desde {@code
     * from}.
     */
    Set<Integer> confirmedServiceYears(UUID user, LocalDateTime from);

    List<Map<String, Object>> activeForUser(UUID callout, UUID user);

    void cancelIneligible(UUID enrollment);
}
