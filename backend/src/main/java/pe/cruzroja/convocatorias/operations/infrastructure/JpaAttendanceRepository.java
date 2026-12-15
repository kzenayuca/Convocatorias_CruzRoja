package pe.cruzroja.convocatorias.operations.infrastructure;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.operations.application.AttendanceDirectoryRepository;
import pe.cruzroja.convocatorias.operations.application.AttendanceRecordRepository;
import pe.cruzroja.convocatorias.operations.application.AttendanceReviewRepository;
import pe.cruzroja.convocatorias.operations.application.EvidenceFile;
import pe.cruzroja.convocatorias.operations.application.JustificationRepository;
import pe.cruzroja.convocatorias.operations.application.MonthlyReportRepository;
import pe.cruzroja.convocatorias.operations.domain.AttendanceReview;
import pe.cruzroja.convocatorias.operations.domain.Justification;
import pe.cruzroja.convocatorias.operations.infrastructure.persistence.AttendanceEntity;
import pe.cruzroja.convocatorias.shared.infrastructure.ManagedEntities;

/**
 * Marcas y confirmaciones con ORM; instantáneas mensuales, decisiones de solo-anexado y SQL
 * histórico delegados de forma explícita al adaptador JDBC heredado.
 */
@Repository
@Transactional
public class JpaAttendanceRepository
        implements AttendanceRecordRepository,
                AttendanceReviewRepository,
                JustificationRepository,
                MonthlyReportRepository,
                AttendanceDirectoryRepository {
    private final ManagedEntities entities;
    private final JdbcAttendanceRepository legacy;

    public JpaAttendanceRepository(JdbcTemplate db, ManagedEntities entities) {
        this.entities = entities;
        this.legacy = new JdbcAttendanceRepository(db);
    }

    // ---- Escrituras migradas a JPA ----

    @Override
    public void mark(UUID id, String action, LocalDateTime at) {
        entities.lock(AttendanceEntity.class, id).storeMark(action, at);
        entities.flush();
    }

    @Override
    public void confirm(
            UUID id,
            LocalDateTime in,
            LocalDateTime out,
            double hours,
            UUID actor,
            String observations) {
        entities.lock(AttendanceEntity.class, id)
                .storeConfirmation(in, out, hours, actor, observations);
        entities.flush();
    }

    // ---- Capacidades heredadas (SQL): registro de asistencia ----

    @Override
    public List<Map<String, Object>> records(UUID user, UUID callout) {
        return legacy.records(user, callout);
    }

    @Override
    public Map<String, Object> find(UUID id, boolean lock) {
        return legacy.find(id, lock);
    }

    @Override
    public Map<String, Object> byEnrollment(UUID id) {
        return legacy.byEnrollment(id);
    }

    @Override
    public void prepareMark(UUID enrollment, UUID user, UUID callout, UUID responsible) {
        legacy.prepareMark(enrollment, user, callout, responsible);
    }

    @Override
    public void correction(
            UUID enrollment, UUID user, UUID callout, UUID responsible, String reason) {
        legacy.correction(enrollment, user, callout, responsible, reason);
    }

    // ---- Capacidades heredadas (SQL): revisiones ----

    @Override
    public void createReview(UUID id, UUID attendance, UUID user, String reason, LocalDateTime at) {
        legacy.createReview(id, attendance, user, reason, at);
    }

    @Override
    public List<Map<String, Object>> reviews(UUID attendance) {
        return legacy.reviews(attendance);
    }

    @Override
    public Map<String, Object> review(UUID request, boolean lock) {
        return legacy.review(request, lock);
    }

    @Override
    public void resolveReview(AttendanceReview.Decision decision) {
        legacy.resolveReview(decision);
    }

    // ---- Capacidades heredadas (SQL): justificaciones ----

    @Override
    public void justify(
            UUID id,
            UUID attendance,
            UUID user,
            String reason,
            LocalDateTime at,
            boolean late,
            String kind) {
        legacy.justify(id, attendance, user, reason, at, late, kind);
    }

    @Override
    public List<Map<String, Object>> justifications(UUID user) {
        return legacy.justifications(user);
    }

    @Override
    public List<Map<String, Object>> justificationHistory(UUID id) {
        return legacy.justificationHistory(id);
    }

    @Override
    public Map<String, Object> justification(UUID id, boolean lock) {
        return legacy.justification(id, lock);
    }

    @Override
    public Map<String, Object> justificationAttendance(UUID id) {
        return legacy.justificationAttendance(id);
    }

    @Override
    public void requestReplacement(
            UUID id,
            UUID enrollment,
            UUID user,
            String reason,
            String proposedName,
            LocalDateTime at) {
        legacy.requestReplacement(id, enrollment, user, reason, proposedName, at);
    }

    @Override
    public void assignedReplacement(UUID id, UUID user) {
        legacy.assignedReplacement(id, user);
    }

    @Override
    public void evidence(UUID id, EvidenceFile file) {
        legacy.evidence(id, file);
    }

    @Override
    public EvidenceFile evidence(UUID id) {
        return legacy.evidence(id);
    }

    @Override
    public void decision(Justification.Decision decision) {
        legacy.decision(decision);
    }

    @Override
    public void adjustment(YearMonth month, UUID user, Justification.Decision decision) {
        legacy.adjustment(month, user, decision);
    }

    // ---- Capacidades heredadas (SQL): reportes mensuales ----

    @Override
    public boolean closed(YearMonth month) {
        return legacy.closed(month);
    }

    @Override
    public List<Map<String, Object>> snapshot(UUID user, YearMonth month) {
        return legacy.snapshot(user, month);
    }

    @Override
    public double deductionDelta(UUID user, YearMonth month) {
        return legacy.deductionDelta(user, month);
    }

    @Override
    public List<Map<String, Object>> monthlyRecords(UUID user, YearMonth month, UUID responsible) {
        return legacy.monthlyRecords(user, month, responsible);
    }

    @Override
    public List<Map<String, Object>> reportUsers(YearMonth month) {
        return legacy.reportUsers(month);
    }

    @Override
    public List<LocalDate> months(UUID user) {
        return legacy.months(user);
    }

    @Override
    public List<Map<String, Object>> reportStatus(YearMonth month) {
        return legacy.reportStatus(month);
    }

    @Override
    public void lockMonthlyCallouts(YearMonth month) {
        legacy.lockMonthlyCallouts(month);
    }

    @Override
    public boolean unfinished(YearMonth month, LocalDateTime now) {
        return legacy.unfinished(month, now);
    }

    @Override
    public void lockReport(YearMonth month) {
        legacy.lockReport(month);
    }

    @Override
    public void saveSnapshot(YearMonth month, UUID user, String name, Map<String, Object> summary) {
        legacy.saveSnapshot(month, user, name, summary);
    }

    @Override
    public void approve(YearMonth month, UUID actor, LocalDateTime at) {
        legacy.approve(month, actor, at);
    }

    // ---- Capacidades heredadas (SQL): directorio ----

    @Override
    public String userName(UUID user) {
        return legacy.userName(user);
    }

    @Override
    public boolean trainingVolunteer(UUID user) {
        return legacy.trainingVolunteer(user);
    }

    @Override
    public List<UUID> chiefs() {
        return legacy.chiefs();
    }

    @Override
    public String userRole(UUID id) {
        return legacy.userRole(id);
    }

    @Override
    public List<Map<String, Object>> users() {
        return legacy.users();
    }
}
