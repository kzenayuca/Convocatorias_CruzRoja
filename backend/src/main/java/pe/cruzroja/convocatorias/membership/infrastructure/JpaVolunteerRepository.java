package pe.cruzroja.convocatorias.membership.infrastructure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.membership.application.AccountsUseCases;
import pe.cruzroja.convocatorias.membership.application.PendingProfileChange;
import pe.cruzroja.convocatorias.membership.application.ProfileChangeRequest;
import pe.cruzroja.convocatorias.membership.application.VolunteerProfile;
import pe.cruzroja.convocatorias.membership.application.VolunteerRepository;
import pe.cruzroja.convocatorias.membership.domain.Volunteer;
import pe.cruzroja.convocatorias.membership.infrastructure.persistence.AccountEntity;
import pe.cruzroja.convocatorias.membership.infrastructure.persistence.VolunteerProfileEntity;
import pe.cruzroja.convocatorias.shared.infrastructure.ManagedEntities;

/**
 * Altas, teléfono y revisión con ORM; consultas, solicitudes de cambio y bloqueos delegados de
 * forma explícita al adaptador JDBC heredado.
 */
@Repository
@Transactional
public class JpaVolunteerRepository implements VolunteerRepository {
    private final ManagedEntities entities;
    private final JdbcVolunteerRepository legacy;

    public JpaVolunteerRepository(JdbcTemplate db, ManagedEntities entities) {
        this.entities = entities;
        this.legacy = new JdbcVolunteerRepository(db);
    }

    // ---- Escrituras migradas a JPA ----

    @Override
    public void register(UUID id, AccountsUseCases.Registration request, String hash) {
        entities.insert(AccountEntity.pending(id, request, hash));
        entities.insert(
                VolunteerProfileEntity.create(id, request.profile().document(), request.phone()));
    }

    @Override
    public void phone(UUID user, String phone) {
        entities.lock(VolunteerProfileEntity.class, user).storePhone(phone);
        entities.flush();
    }

    @Override
    public void save(Volunteer volunteer, String comment) {
        entities.lock(AccountEntity.class, volunteer.id()).storeReview(volunteer, comment);
        entities.lock(VolunteerProfileEntity.class, volunteer.id()).storeQualifications(volunteer);
        entities.flush();
    }

    // ---- Capacidades heredadas (SQL) ----

    @Override
    public VolunteerProfile profile(UUID id) {
        return legacy.profile(id);
    }

    @Override
    public List<VolunteerProfile> users() {
        return legacy.users();
    }

    @Override
    public void requestChange(UUID id, AccountsUseCases.Profile profile) {
        legacy.requestChange(id, profile);
    }

    @Override
    public boolean hasPendingChange(UUID user) {
        return legacy.hasPendingChange(user);
    }

    @Override
    public List<UUID> chiefs() {
        return legacy.chiefs();
    }

    @Override
    public List<ProfileChangeRequest> profileRequests(UUID user) {
        return legacy.profileRequests(user);
    }

    @Override
    public ProfileChangeRequest profileRequest(UUID request) {
        return legacy.profileRequest(request);
    }

    @Override
    public void resolveChange(
            UUID request, boolean approved, String comment, UUID actor, LocalDateTime at) {
        legacy.resolveChange(request, approved, comment, actor, at);
    }

    @Override
    public List<PendingProfileChange> changes() {
        return legacy.changes();
    }

    @Override
    public PendingProfileChange lockChange(UUID id) {
        return legacy.lockChange(id);
    }

    @Override
    public void approveChange(UUID id, PendingProfileChange change) {
        legacy.approveChange(id, change);
    }

    @Override
    public void deleteChange(UUID id) {
        legacy.deleteChange(id);
    }

    @Override
    public void lock(UUID id) {
        legacy.lock(id);
    }
}
