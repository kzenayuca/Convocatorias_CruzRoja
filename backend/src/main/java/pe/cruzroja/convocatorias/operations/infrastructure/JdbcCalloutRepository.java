package pe.cruzroja.convocatorias.operations.infrastructure;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.infrastructure.JdbcSupport;

public class JdbcCalloutRepository extends JdbcSupport implements CalloutRepository {
    public JdbcCalloutRepository(JdbcTemplate db) {
        super(db);
    }

    private static final CalloutViewMapper VIEW_MAPPER = new CalloutViewMapper();
    static final String VIEW =
            """
        SELECT c.id,c.title,c.description,c.start_at,c.end_at,c.deadline,c.location,c.requirements,
        c.status,c.kind,c.area,c.contact,c.responsible_id,c.created_by,c.opened_at,c.closed_at,c.observations,
        c.service_code,c.service_type,c.service_category,c.code_year,c.code_sequence,c.code_created_at,c.total_volunteers,c.socorrista_slots,c.graduate_slots,c.trainee_slots,c.radio_slots,c.pilot_slots,c.planned_hours,
        (c.team_photo IS NOT NULL) AS has_photo,c.photo_uploaded_at,u.name AS responsible_name
        FROM callouts c LEFT JOIN users u ON u.id=c.responsible_id
        """;

    /** Gestión: misma regla que {@code CalloutWorkflow.canEdit} para el responsable graduado. */
    private static final String MANAGED =
            "(c.responsible_id=? AND EXISTS(SELECT 1 FROM enrollments r WHERE r.callout_id=c.id"
                    + " AND r.volunteer_id=? AND r.position='RESPONSABLE'"
                    + " AND r.status='CONFIRMADA'))";

    /** Historial: misma regla que {@link #attended(UUID, UUID)}. */
    private static final String ATTENDED =
            "EXISTS(SELECT 1 FROM attendance_records a WHERE a.callout_id=c.id"
                    + " AND a.volunteer_id=? AND a.check_in IS NOT NULL)";

    /**
     * Vigentes: publicada y {@code CalloutWorkflow.compatible}. Un voluntario activo siempre
     * califica para GRADUADO (graduado) o FORMACION (no graduado), que no exigen cupo; por eso la
     * compatibilidad se reduce a cuenta activa, ciclo anual del año del servicio y ausencia de
     * cruce con {@link #overlaps}.
     */
    private static final String PUBLISHED_COMPATIBLE =
            "c.status IN ('ABIERTA','CERRADA')"
                    + " AND EXISTS(SELECT 1 FROM users v"
                    + " JOIN volunteer_profiles vp ON vp.user_id=v.id"
                    + " WHERE v.id=? AND v.status='ACTIVO' AND v.role='VOLUNTARIO'"
                    + " AND (NOT v.graduated OR EXISTS(SELECT 1 FROM annual_enrollments ae"
                    + " WHERE ae.user_id=v.id"
                    + " AND ae.year=CAST(EXTRACT(YEAR FROM c.start_at) AS INTEGER))))"
                    + " AND NOT EXISTS(SELECT 1 FROM enrollments oe"
                    + " JOIN callouts o ON o.id=oe.callout_id"
                    + " WHERE oe.volunteer_id=? AND oe.status='CONFIRMADA'"
                    + " AND o.status<>'CANCELADA' AND o.id<>c.id"
                    + " AND o.start_at<c.end_at AND o.end_at>c.start_at)";

    private static final String SEARCHABLE =
            "lower(concat_ws(' ',c.service_code,c.title,c.service_type,c.location))"
                    + " LIKE ? ESCAPE '\\'";

    public CalloutView snapshot(UUID id, boolean lock) {
        return findView(VIEW + " WHERE c.id=?" + (lock ? " FOR UPDATE OF c" : ""), id);
    }

    public CalloutView view(UUID id) {
        return findView(VIEW + " WHERE c.id=?", id);
    }

    private CalloutView findView(String sql, UUID id) {
        var result = db.query(sql, VIEW_MAPPER, id);
        if (result.isEmpty()) throw new pe.cruzroja.convocatorias.shared.application.NotFound();
        return result.get(0);
    }

    public CalloutPage<CalloutView> page(CalloutQuery query) {
        var args = new ArrayList<Object>();
        String where = listingFilter(query, args);
        String count = "SELECT count(*) FROM callouts c" + where;
        long total = requiredScalar(count, Long.class, args.toArray());
        if (total == 0 || query.offset() >= total)
            return CalloutPage.of(List.of(), query.page(), query.size(), total);
        args.add(query.size());
        args.add(query.offset());
        var items =
                db.query(
                        VIEW + where + " ORDER BY c.start_at,c.id LIMIT ? OFFSET ?",
                        VIEW_MAPPER,
                        args.toArray());
        return CalloutPage.of(items, query.page(), query.size(), total);
    }

    private static String listingFilter(CalloutQuery query, List<Object> args) {
        var sql = new StringBuilder(query.history() ? " WHERE c.end_at<=?" : " WHERE c.end_at>?");
        args.add(query.now());
        var viewer = query.viewer();
        if (!viewer.chief()) {
            sql.append(" AND (");
            if (viewer.responsibleCandidate()) {
                sql.append(MANAGED).append(" OR ");
                args.add(viewer.id());
                args.add(viewer.id());
            }
            if (query.history()) {
                sql.append(ATTENDED);
                args.add(viewer.id());
            } else {
                sql.append('(').append(PUBLISHED_COMPATIBLE).append(')');
                args.add(viewer.id());
                args.add(viewer.id());
            }
            sql.append(')');
        }
        if (query.search() != null) {
            sql.append(" AND (").append(SEARCHABLE);
            args.add("%" + escapeLike(query.search()) + "%");
            if (!query.statuses().isEmpty()) {
                sql.append(" OR c.status IN (")
                        .append(placeholders(query.statuses().size()))
                        .append(')');
                query.statuses().stream().map(Enum::name).sorted().forEach(args::add);
            }
            sql.append(')');
        }
        return sql.toString();
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }

    public List<CalloutView> views() {
        return db.query(VIEW + " ORDER BY c.start_at,c.id", VIEW_MAPPER);
    }

    public List<CalloutView> schedule(LocalDate day, UUID user) {
        String own =
                user == null
                        ? ""
                        : " AND EXISTS(SELECT 1 FROM enrollments e WHERE e.callout_id=c.id AND e.volunteer_id=? AND e.status='CONFIRMADA')";
        return user == null
                ? db.query(
                        VIEW + " WHERE c.start_at<? AND c.end_at>? ORDER BY c.start_at,c.id",
                        VIEW_MAPPER,
                        day.plusDays(1).atStartOfDay(),
                        day.atStartOfDay())
                : db.query(
                        VIEW
                                + " WHERE c.start_at<? AND c.end_at>?"
                                + own
                                + " ORDER BY c.start_at,c.id",
                        VIEW_MAPPER,
                        day.plusDays(1).atStartOfDay(),
                        day.atStartOfDay(),
                        user);
    }

    public List<Callout.Member> members(UUID id) {
        return db.query(
                "SELECT e.volunteer_id,e.position,u.graduated FROM enrollments e JOIN users u ON u.id=e.volunteer_id WHERE e.callout_id=? AND e.status='CONFIRMADA'",
                (r, n) ->
                        new Callout.Member(
                                r.getObject(1, UUID.class), r.getString(2), r.getBoolean(3)),
                id);
    }

    public Map<UUID, List<Callout.Member>> membersByCallout(Collection<UUID> callouts) {
        var teams = new LinkedHashMap<UUID, List<Callout.Member>>();
        if (callouts.isEmpty()) return teams;
        callouts.forEach(id -> teams.put(id, new ArrayList<>()));
        db.query(
                "SELECT e.callout_id,e.volunteer_id,e.position,u.graduated FROM enrollments e JOIN users u ON u.id=e.volunteer_id WHERE e.callout_id IN ("
                        + placeholders(callouts.size())
                        + ") AND e.status='CONFIRMADA'",
                (RowCallbackHandler)
                        r ->
                                teams.get(r.getObject(1, UUID.class))
                                        .add(
                                                new Callout.Member(
                                                        r.getObject(2, UUID.class),
                                                        r.getString(3),
                                                        r.getBoolean(4))),
                callouts.toArray());
        teams.replaceAll((id, team) -> List.copyOf(team));
        return teams;
    }

    public Participant participant(UUID id) {
        var p =
                row(
                        "SELECT u.status,u.role,u.graduated,p.radio_qualified,p.pilot_qualified FROM users u JOIN volunteer_profiles p ON p.user_id=u.id WHERE u.id=?",
                        id);
        return new Participant(
                "ACTIVO".equals(p.get("status")),
                "VOLUNTARIO".equals(p.get("role")),
                Boolean.TRUE.equals(p.get("graduated")),
                Boolean.TRUE.equals(p.get("radio_qualified")),
                Boolean.TRUE.equals(p.get("pilot_qualified")));
    }

    public boolean overlaps(UUID callout, UUID user, LocalDateTime start, LocalDateTime end) {
        return requiredScalar(
                        "SELECT count(*) FROM enrollments e JOIN callouts c ON c.id=e.callout_id WHERE e.volunteer_id=? AND e.status='CONFIRMADA' AND c.status<>'CANCELADA' AND c.id<>? AND c.start_at<? AND c.end_at>?",
                        Integer.class,
                        user,
                        callout,
                        end,
                        start)
                > 0;
    }

    public boolean attended(UUID id, UUID user) {
        return requiredScalar(
                        "SELECT count(*) FROM attendance_records WHERE callout_id=? AND volunteer_id=? AND check_in IS NOT NULL",
                        Integer.class,
                        id,
                        user)
                > 0;
    }

    public List<String> replacementPositions(UUID id) {
        return db.queryForList(
                "SELECT DISTINCT position FROM enrollments WHERE callout_id=? AND status='CONFIRMADA' AND cancellation_requested_at IS NOT NULL",
                String.class,
                id);
    }

    public String responsiblePhone(UUID id, UUID user) {
        return db
                .queryForList(
                        "SELECT p.phone FROM volunteer_profiles p JOIN enrollments e ON e.volunteer_id=p.user_id WHERE p.user_id=? AND e.callout_id=? AND e.position='RESPONSABLE' AND e.status='CONFIRMADA'",
                        String.class,
                        user,
                        id)
                .stream()
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    public Map<UUID, String> responsiblePhones(Collection<UUID> callouts) {
        var phones = new LinkedHashMap<UUID, String>();
        if (callouts.isEmpty()) return phones;
        db.query(
                "SELECT c.id,p.phone FROM callouts c JOIN enrollments e ON e.callout_id=c.id AND e.volunteer_id=c.responsible_id JOIN volunteer_profiles p ON p.user_id=c.responsible_id WHERE c.id IN ("
                        + placeholders(callouts.size())
                        + ") AND e.position='RESPONSABLE' AND e.status='CONFIRMADA' AND p.phone IS NOT NULL",
                (RowCallbackHandler)
                        r -> phones.putIfAbsent(r.getObject(1, UUID.class), r.getString(2)),
                callouts.toArray());
        return phones;
    }

    public List<UUID> activeUsers() {
        return db.queryForList("SELECT id FROM users WHERE status='ACTIVO'", UUID.class);
    }

    public boolean annualEligible(UUID user, int year) {
        return requiredScalar(
                "SELECT NOT u.graduated OR EXISTS(SELECT 1 FROM annual_enrollments a WHERE a.user_id=u.id AND a.year=?) FROM users u WHERE u.id=?",
                Boolean.class,
                year,
                user);
    }

    public Map<Integer, Boolean> annualEligibility(UUID user, Collection<Integer> years) {
        var eligibility = new HashMap<Integer, Boolean>();
        if (years.isEmpty()) return eligibility;
        var args = new ArrayList<Object>(years);
        args.add(user);
        db.query(
                "SELECT y.year,NOT u.graduated OR EXISTS(SELECT 1 FROM annual_enrollments a WHERE a.user_id=u.id AND a.year=y.year) FROM (VALUES "
                        + String.join(
                                ",", Collections.nCopies(years.size(), "(CAST(? AS INTEGER))"))
                        + ") AS y(year) CROSS JOIN users u WHERE u.id=?",
                (RowCallbackHandler) r -> eligibility.put(r.getInt(1), r.getBoolean(2)),
                args.toArray());
        return eligibility;
    }

    public int nextCodeSequence(String category, int year) {
        return requiredScalar(
                "INSERT INTO service_code_counters(category,year,last_value) VALUES (?,?,1) ON CONFLICT(category,year) DO UPDATE SET last_value=service_code_counters.last_value+1 RETURNING last_value",
                Integer.class,
                category,
                year);
    }

    public boolean codeReserved(String code) {
        return requiredScalar(
                "SELECT EXISTS(SELECT 1 FROM service_code_history WHERE lower(service_code)=lower(?)) OR EXISTS(SELECT 1 FROM callouts WHERE lower(service_code)=lower(?))",
                Boolean.class,
                code,
                code);
    }

    public void generatedCode(UUID id, ServiceCode code) {
        db.update(
                "UPDATE callouts SET service_category=?,code_year=?,code_sequence=?,code_created_at=? WHERE id=?",
                code.category(),
                code.createdAt().getYear(),
                code.sequence(),
                code.createdAt(),
                id);
    }

    public void create(UUID id, ServicesUseCases.Callout r, UUID creator, String code) {
        int total = r.capacity().total();
        db.update(
                """
            INSERT INTO callouts(id,title,description,start_at,end_at,deadline,location,requirements,minimum_level,
            capacity,minimum_participants,status,kind,area,contact,created_by,service_code,service_type,
            socorrista_slots,radio_slots,pilot_slots,graduate_slots,total_volunteers) VALUES (?,?,?,?,?,?,?,?,?,?,?,'BORRADOR',?,?,?,?,?,?,?,?,?,?,?)
            """,
                id,
                r.title(),
                r.description(),
                r.window().start(),
                r.window().end(),
                r.window().deadline(),
                r.location(),
                r.requirements(),
                "BASICO",
                total,
                total,
                r.kind(),
                r.area(),
                "",
                creator,
                code,
                r.serviceType(),
                total - r.capacity().radio() - r.capacity().pilots(),
                r.capacity().radio(),
                r.capacity().pilots(),
                r.capacity().graduates(),
                total);
    }

    public void edit(UUID id, ServicesUseCases.Callout r, String code) {
        int total = r.capacity().total();
        db.update(
                "UPDATE callouts SET title=?,description=?,start_at=?,end_at=?,deadline=?,location=?,requirements=?,capacity=?,minimum_participants=?,kind=?,area=?,service_code=?,service_type=?,socorrista_slots=?,radio_slots=?,pilot_slots=?,graduate_slots=?,trainee_slots=0,total_volunteers=? WHERE id=?",
                r.title(),
                r.description(),
                r.window().start(),
                r.window().end(),
                r.window().deadline(),
                r.location(),
                r.requirements(),
                total,
                total,
                r.kind(),
                r.area(),
                code,
                r.serviceType(),
                total - r.capacity().radio() - r.capacity().pilots(),
                r.capacity().radio(),
                r.capacity().pilots(),
                r.capacity().graduates(),
                total,
                id);
    }

    public void recordCode(UUID id, String code, String type, UUID actor) {
        if (code != null)
            db.update(
                    "INSERT INTO service_code_history(id,callout_id,service_code,service_type,assigned_by) VALUES (?,?,?,?,?)",
                    UUID.randomUUID(),
                    id,
                    code,
                    type,
                    actor);
    }

    public List<Map<String, Object>> codes() {
        return rows(
                "SELECT h.*,u.name AS assigned_name FROM service_code_history h LEFT JOIN users u ON u.id=h.assigned_by ORDER BY h.assigned_at DESC,h.id DESC LIMIT 100");
    }

    public void status(UUID id, CalloutStatus status) {
        db.update("UPDATE callouts SET status=? WHERE id=?", status.name(), id);
    }

    public void cancel(UUID id, String reason) {
        db.update("UPDATE callouts SET status='CANCELADA',observations=? WHERE id=?", reason, id);
        db.update(
                "UPDATE enrollments SET status='CANCELADA',comment=? WHERE callout_id=? AND status IN ('CONFIRMADA','PENDIENTE','PENDIENTE_REEMPLAZO')",
                reason,
                id);
    }

    public void operation(UUID id, CalloutAction action, String observations, LocalDateTime at) {
        if (action == CalloutAction.ABRIR)
            db.update(
                    "UPDATE callouts SET opened_at=?,observations=? WHERE id=?",
                    at,
                    observations,
                    id);
        else
            db.update(
                    "UPDATE callouts SET closed_at=?,status='FINALIZADA',observations=? WHERE id=?",
                    at,
                    observations,
                    id);
    }

    public List<Map<String, Object>> responsibleCandidates(UUID id) {
        return rows(
                "SELECT u.id,u.name,u.surnames FROM users u JOIN enrollments e ON e.volunteer_id=u.id WHERE u.status='ACTIVO' AND u.role='VOLUNTARIO' AND u.graduated=true AND e.callout_id=? AND e.status='CONFIRMADA' AND e.position IN ('SOCORRISTA','GRADUADO','FORMACION') AND e.cancellation_requested_at IS NULL ORDER BY u.name,u.surnames",
                id);
    }

    public void changeResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at, String reason) {
        db.update(
                "UPDATE enrollments SET position='SOCORRISTA',comment='Responsabilidad retirada; conserva su inscripción como voluntario' WHERE callout_id=? AND position='RESPONSABLE' AND status='CONFIRMADA'",
                id);
        if (next != null)
            db.update(
                    "UPDATE enrollments SET position='RESPONSABLE',reviewed_at=?,assigned_by=?,assigned_at=?,requirements_accepted=true,comment='Responsabilidad reasignada por jefatura' WHERE callout_id=? AND volunteer_id=?",
                    at,
                    actor,
                    at,
                    id,
                    next);
        auditResponsible(id, previous, next, actor, at, reason);
        db.update("UPDATE callouts SET responsible_id=? WHERE id=?", next, id);
    }

    public void synchronizeResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at) {
        if (!Objects.equals(previous, next))
            auditResponsible(
                    id,
                    previous,
                    next,
                    actor,
                    at,
                    "Actualización por revisión de inscripción, cuenta o habilitaciones");
        db.update("UPDATE callouts SET responsible_id=? WHERE id=?", next, id);
    }

    private void auditResponsible(
            UUID id, UUID previous, UUID next, UUID actor, LocalDateTime at, String reason) {
        db.update(
                "INSERT INTO responsible_history(id,callout_id,previous_user_id,next_user_id,changed_by,changed_at,reason) VALUES (?,?,?,?,?,?,?)",
                UUID.randomUUID(),
                id,
                previous,
                next,
                actor,
                at,
                reason);
    }

    public List<Map<String, Object>> responsibleHistory(UUID id) {
        return rows(
                "SELECT h.*,u.name AS changed_name,o.name AS previous_name,n.name AS next_name FROM responsible_history h JOIN users u ON u.id=h.changed_by LEFT JOIN users o ON o.id=h.previous_user_id LEFT JOIN users n ON n.id=h.next_user_id WHERE h.callout_id=? ORDER BY h.changed_at DESC,h.id",
                id);
    }

    public void photo(UUID id, byte[] bytes, String type, UUID actor, LocalDateTime at) {
        db.update(
                "INSERT INTO callout_photo_archive(id,callout_id,photo,photo_type,uploaded_by,uploaded_at) SELECT ?,id,team_photo,photo_type,photo_uploaded_by,photo_uploaded_at FROM callouts WHERE id=? AND team_photo IS NOT NULL",
                UUID.randomUUID(),
                id);
        db.update(
                "UPDATE callouts SET team_photo=?,photo_type=?,photo_uploaded_by=?,photo_uploaded_at=? WHERE id=?",
                bytes,
                type,
                actor,
                at,
                id);
    }

    public TeamPhoto photo(UUID id) {
        var c = row("SELECT team_photo,photo_type FROM callouts WHERE id=?", id);
        if (c.get("team_photo") == null)
            throw new pe.cruzroja.convocatorias.shared.application.NotFound();
        return new TeamPhoto((byte[]) c.get("team_photo"), (String) c.get("photo_type"));
    }

    public List<Map<String, Object>> photos(UUID user) {
        return rows(
                "SELECT c.id,c.title,c.start_at FROM callouts c WHERE c.team_photo IS NOT NULL AND EXISTS(SELECT 1 FROM attendance_records a WHERE a.callout_id=c.id AND a.volunteer_id=? AND a.check_in IS NOT NULL) ORDER BY c.start_at DESC",
                user);
    }
}
