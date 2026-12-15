package pe.cruzroja.convocatorias.operations.infrastructure;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.persistence.EnrollmentEntity;
import pe.cruzroja.convocatorias.shared.infrastructure.ManagedEntities;

/**
 * Escrituras con ORM; lecturas, bloqueos y proyecciones SQL delegadas de forma explícita al
 * adaptador JDBC heredado. Cada escritura ORM hace flush para que el SQL de la misma transacción
 * vea el cambio.
 */
@Repository
@Transactional
public class JpaEnrollmentRepository implements EnrollmentRepository {
    private final ManagedEntities entities;
    private final JdbcEnrollmentRepository legacy;

    public JpaEnrollmentRepository(JdbcTemplate db, ManagedEntities entities) {
        this.entities = entities;
        this.legacy = new JdbcEnrollmentRepository(db);
    }

    // ---- Escrituras migradas a JPA ----

    @Override
    public void save(
            UUID existing,
            UUID user,
            UUID callout,
            String position,
            UUID replacement,
            UUID assignedBy,
            LocalDateTime at)
            throws IllegalArgumentException {
        var entity =
                existing == null
                        ? EnrollmentEntity.create(UUID.randomUUID(), user, callout)
                        : entities.lock(EnrollmentEntity.class, existing);
        entity.accept(position, replacement, assignedBy, at);
        if (existing == null) {
            entities.insert(entity);
        } else {
            entities.flush();
        }
    }

    @Override
    public void cancellation(UUID id, String reason, LocalDateTime at) {
        entities.lock(EnrollmentEntity.class, id).requestCancellation(reason, at);
        entities.flush();
    }

    @Override
    public void clearCancellation(UUID id) {
        entities.lock(EnrollmentEntity.class, id).clearCancellation();
        entities.flush();
    }

    @Override
    public void cancelReplaced(UUID id) throws IllegalArgumentException {
        entities.lock(EnrollmentEntity.class, id).cancelForReplacement();
        entities.flush();
    }

    @Override
    public void review(UUID id, boolean approved, String comment, LocalDateTime at) {
        entities.lock(EnrollmentEntity.class, id).storeReview(approved, comment, at);
        entities.flush();
    }

    @Override
    public void cancelIneligible(UUID id) {
        entities.lock(EnrollmentEntity.class, id).storeIneligibleCancellation();
        entities.flush();
    }

    // ---- Capacidades heredadas (SQL): lecturas y bloqueos ----

    @Override
    public Map<String, Object> find(UUID id, boolean lock) {
        return legacy.find(id, lock);
    }

    @Override
    public List<Map<String, Object>> byUser(UUID callout, UUID user, boolean lock) {
        return legacy.byUser(callout, user, lock);
    }

    @Override
    public Map<UUID, List<Map<String, Object>>> byUserInCallouts(
            Collection<UUID> callouts, UUID user) {
        return legacy.byUserInCallouts(callouts, user);
    }

    @Override
    public void lockVolunteer(UUID user) {
        legacy.lockVolunteer(user);
    }

    @Override
    public List<Map<String, Object>> candidates(UUID callout) {
        return legacy.candidates(callout);
    }

    @Override
    public List<Map<String, Object>> applicants(UUID callout) {
        return legacy.applicants(callout);
    }

    @Override
    public List<Map<String, Object>> mine(UUID user) {
        return legacy.mine(user);
    }

    @Override
    public int pendingReplacements(UUID enrollment) {
        return legacy.pendingReplacements(enrollment);
    }

    @Override
    public boolean replacementRequested(UUID callout, UUID user) {
        return legacy.replacementRequested(callout, user);
    }

    @Override
    public List<UUID> commitments(UUID user) {
        return legacy.commitments(user);
    }

    @Override
    public Set<Integer> confirmedServiceYears(UUID user, LocalDateTime from) {
        return legacy.confirmedServiceYears(user, from);
    }

    @Override
    public List<Map<String, Object>> activeForUser(UUID callout, UUID user) {
        return legacy.activeForUser(callout, user);
    }
}
