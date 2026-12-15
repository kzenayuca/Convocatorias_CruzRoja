package pe.cruzroja.convocatorias.operations.infrastructure;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.operations.application.CalloutPage;
import pe.cruzroja.convocatorias.operations.application.CalloutQuery;
import pe.cruzroja.convocatorias.operations.application.CalloutRepository;
import pe.cruzroja.convocatorias.operations.application.CalloutView;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.CalloutAction;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.Participant;
import pe.cruzroja.convocatorias.operations.domain.ServiceCode;
import pe.cruzroja.convocatorias.operations.infrastructure.persistence.CalloutEntity;
import pe.cruzroja.convocatorias.operations.infrastructure.persistence.CalloutJpaRepository;
import pe.cruzroja.convocatorias.shared.application.VolunteerEligibility;
import pe.cruzroja.convocatorias.shared.infrastructure.ManagedEntities;

/**
 * Comandos de la convocatoria con ORM; proyecciones, reservas de código, responsables y fotos
 * delegados de forma explícita al adaptador JDBC heredado.
 */
@Repository
@Transactional
public class JpaCalloutRepository implements CalloutRepository {
    private final JdbcTemplate db;
    private final ManagedEntities entities;
    private final CalloutJpaRepository callouts;
    private final JdbcCalloutRepository legacy;

    public JpaCalloutRepository(
            JdbcTemplate db,
            VolunteerEligibility volunteers,
            ManagedEntities entities,
            CalloutJpaRepository callouts) {
        this.db = db;
        this.entities = entities;
        this.callouts = callouts;
        this.legacy = new JdbcCalloutRepository(db, volunteers);
    }

    // ---- Comandos migrados a JPA ----

    @Override
    public void create(UUID id, ServicesUseCases.Callout request, UUID creator, String code) {
        callouts.saveAndFlush(CalloutEntity.draft(id, request, creator, code));
    }

    @Override
    public void edit(UUID id, ServicesUseCases.Callout request, String code) {
        entities.lock(CalloutEntity.class, id).apply(request, code);
        entities.flush();
    }

    @Override
    public void status(UUID id, CalloutStatus status) {
        entities.lock(CalloutEntity.class, id).storeStatus(status.name());
        entities.flush();
    }

    @Override
    public void cancel(UUID id, String reason) {
        entities.lock(CalloutEntity.class, id).storeCancellation(reason);
        entities.flush();
        db.update(
                """
                UPDATE enrollments SET status='CANCELADA',comment=?
                WHERE callout_id=? AND status IN ('CONFIRMADA','PENDIENTE','PENDIENTE_REEMPLAZO')
                """,
                reason,
                id);
    }

    @Override
    public void operation(UUID id, CalloutAction action, String observations, LocalDateTime at) {
        entities.lock(CalloutEntity.class, id).storeOperation(action, observations, at);
        entities.flush();
    }

    // ---- Capacidades heredadas (SQL): lecturas ----

    @Override
    public CalloutView snapshot(UUID id, boolean lock) {
        return legacy.snapshot(id, lock);
    }

    @Override
    public CalloutView view(UUID id) {
        return legacy.view(id);
    }

    @Override
    public List<CalloutView> views() {
        return legacy.views();
    }

    @Override
    public CalloutPage<CalloutView> page(CalloutQuery query) {
        return legacy.page(query);
    }

    @Override
    public List<CalloutView> schedule(LocalDate day, UUID volunteer) {
        return legacy.schedule(day, volunteer);
    }

    @Override
    public boolean attended(UUID callout, UUID volunteer) {
        return legacy.attended(callout, volunteer);
    }

    @Override
    public String responsiblePhone(UUID callout, UUID volunteer) {
        return legacy.responsiblePhone(callout, volunteer);
    }

    @Override
    public Map<UUID, String> responsiblePhones(Collection<UUID> callouts) {
        return legacy.responsiblePhones(callouts);
    }

    // ---- Capacidades heredadas (SQL): elegibilidad ----

    @Override
    public List<Callout.Member> members(UUID id) {
        return legacy.members(id);
    }

    @Override
    public Participant participant(UUID id) {
        return legacy.participant(id);
    }

    @Override
    public boolean overlaps(UUID callout, UUID volunteer, LocalDateTime start, LocalDateTime end) {
        return legacy.overlaps(callout, volunteer, start, end);
    }

    @Override
    public List<String> replacementPositions(UUID callout) {
        return legacy.replacementPositions(callout);
    }

    @Override
    public List<UUID> activeUsers() {
        return legacy.activeUsers();
    }

    @Override
    public boolean annualEligible(UUID volunteer, int year) {
        return legacy.annualEligible(volunteer, year);
    }

    @Override
    public Map<UUID, List<Callout.Member>> membersByCallout(Collection<UUID> callouts) {
        return legacy.membersByCallout(callouts);
    }

    @Override
    public Map<Integer, Boolean> annualEligibility(UUID volunteer, Collection<Integer> years) {
        return legacy.annualEligibility(volunteer, years);
    }

    // ---- Capacidades heredadas (SQL): códigos de servicio ----

    @Override
    public int nextCodeSequence(String category, int year) {
        return legacy.nextCodeSequence(category, year);
    }

    @Override
    public boolean codeReserved(String code) {
        return legacy.codeReserved(code);
    }

    @Override
    public void generatedCode(UUID id, ServiceCode code) {
        legacy.generatedCode(id, code);
    }

    @Override
    public void recordCode(UUID id, String code, String type, UUID actor) {
        legacy.recordCode(id, code, type, actor);
    }

    @Override
    public List<Map<String, Object>> codes() {
        return legacy.codes();
    }

    // ---- Capacidades heredadas (SQL): responsable ----

    @Override
    public List<Map<String, Object>> responsibleCandidates(UUID id) {
        return legacy.responsibleCandidates(id);
    }

    @Override
    public void changeResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at, String reason) {
        legacy.changeResponsible(id, previous, next, actor, at, reason);
    }

    @Override
    public void synchronizeResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at) {
        legacy.synchronizeResponsible(id, previous, next, actor, at);
    }

    @Override
    public List<Map<String, Object>> responsibleHistory(UUID id) {
        return legacy.responsibleHistory(id);
    }

    @Override
    public void photo(UUID id, byte[] bytes, String type, UUID actor, LocalDateTime at) {
        legacy.photo(id, bytes, type, actor, at);
    }

    @Override
    public TeamPhoto photo(UUID id) {
        return legacy.photo(id);
    }

    @Override
    public List<Map<String, Object>> photos(UUID volunteer) {
        return legacy.photos(volunteer);
    }
}
