package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.operations.application.AttendanceBalances.*;
import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.*;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Marcación de asistencia, confirmación de horas y revisión de marcas. */
public class AttendanceUseCases extends UseCaseSupport {
    private static final String CHECK_IN = "check_in";
    private static final String START_AT = "start_at";
    private static final String CALLOUT_ID = "callout_id";
    private static final String VOLUNTEER_ID = "volunteer_id";
    private static final String STATUS = "status";
    private static final String CANCELADA = "CANCELADA";
    private static final String PENDIENTE = "PENDIENTE";
    private static final String REVISION = "REVISION";
    private static final String REVIEW_LINK = "/services?review=";
    private final AttendanceRecordRepository attendanceRecords;
    private final AttendanceReviewRepository attendanceReviews;
    private final AttendanceDirectoryRepository userDirectory;
    private final EnrollmentRepository enrollments;
    private final CalloutReadRepository callouts;
    private final CalloutWorkflow services;
    private final MonthlyLedger ledger;
    private final GraduationTracking graduation;

    public record Repositories(
            AttendanceRecordRepository attendanceRecords,
            AttendanceReviewRepository attendanceReviews,
            AttendanceDirectoryRepository userDirectory,
            EnrollmentRepository enrollments,
            CalloutReadRepository callouts) {}

    public AttendanceUseCases(
            Repositories repositories,
            CalloutWorkflow services,
            MonthlyLedger ledger,
            GraduationTracking graduation,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.attendanceRecords = repositories.attendanceRecords();
        this.attendanceReviews = repositories.attendanceReviews();
        this.userDirectory = repositories.userDirectory();
        this.enrollments = repositories.enrollments();
        this.callouts = repositories.callouts();
        this.services = services;
        this.ledger = ledger;
        this.graduation = graduation;
    }

    public record Mark(String action) {
        public Mark {
            required(action, 30, "Acción");
        }
    }

    public record Confirmation(
            LocalDateTime checkIn, LocalDateTime checkOut, Double hours, String observations) {
        public Confirmation {
            valid(checkIn != null && checkOut != null, "Indica entrada y salida.");
            valid(hours == null || hours >= 0, "Horas no válidas.");
            required(observations, 3000, "Observaciones");
        }
    }

    public record Reason(String reason) {
        public Reason {
            required(reason, 3000, "Motivo");
        }
    }

    public record Resolution(boolean approved, String comment) {
        public Resolution {
            required(comment, 3000, "Motivo");
        }
    }

    private List<Map<String, Object>> records(UUID user, UUID callout) {
        return attendanceRecords.records(user, callout).stream()
                .map(this::withComputedFields)
                .toList();
    }

    private Map<String, Object> withComputedFields(Map<String, Object> attendance) {
        attendance.put(
                "late_minutes",
                ServiceRules.lateSeconds(time(attendance, START_AT), time(attendance, CHECK_IN))
                        / 60.0);
        attendance.put("month_closed", ledger.closed(YearMonth.from(time(attendance, START_AT))));
        attendance.put("deduction", rounded(deduction(attendance)));
        attendance.put("review_requests", attendanceReviews.reviews(id(attendance, "id")));
        return attendance;
    }

    public List<Map<String, Object>> mine() {
        return records(actor().id(), null);
    }

    public List<Map<String, Object>> team(UUID calloutId) {
        services.operationPermission(callouts.snapshot(calloutId, false));
        return records(null, calloutId);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void mark(UUID enrollmentId, Mark request) {
        var enrollment = ownEnrollment(enrollmentId, "Solo puedes marcar tu asistencia.");
        var callout = services.locked(id(enrollment, CALLOUT_ID));
        ledger.ensureOpen(callout);
        enrollment = enrollments.find(enrollmentId, false);
        ensureConfirmedService(
                enrollment, callout, "Necesitas una inscripción confirmada de servicio.");
        ensureServiceInProgress(callout);
        ensureWithinMarkingWindow(callout);
        attendanceRecords.prepareMark(
                enrollmentId, actor().id(), callout.id(), reviewerOf(callout));
        var attendance = attendanceRecords.byEnrollment(enrollmentId);
        validateMarkAction(request.action(), callout, attendance);
        attendanceRecords.mark(id(attendance, "id"), request.action(), now());
        if (request.action().equals("SALIDA"))
            notifyReviewers(
                    callout,
                    "Marcas de " + userDirectory.userName(actor().id()) + " listas para validar.",
                    "/callouts/" + callout.id() + "?attendance=" + attendance.get("id"));
    }

    private Map<String, Object> ownEnrollment(UUID enrollmentId, String deniedMessage) {
        var enrollment = enrollments.find(enrollmentId, false);
        require(actor().id().equals(enrollment.get(VOLUNTEER_ID)), deniedMessage);
        return enrollment;
    }

    private static void ensureConfirmedService(
            Map<String, Object> enrollment, CalloutView callout, String message) {
        valid(
                text(enrollment, STATUS).equals("CONFIRMADA") && callout.kind().equals("SERVICIO"),
                message);
    }

    private static void ensureServiceInProgress(CalloutView callout) {
        valid(
                callout.openedAt() != null
                        && callout.closedAt() == null
                        && !callout.status().equals(CANCELADA),
                "El encargado debe abrir el servicio y aún no cerrarlo.");
    }

    private void ensureWithinMarkingWindow(CalloutView callout) {
        valid(
                !now().isBefore(callout.startAt().minusHours(1))
                        && !now().isAfter(callout.endAt().plusHours(1)),
                "Marcación fuera de la ventana del servicio. Solicita revisión.");
    }

    /** Quien valida la asistencia: el responsable del servicio o, si no hay, el propio actor. */
    private UUID reviewerOf(CalloutView callout) {
        return callout.responsibleId() == null ? actor().id() : callout.responsibleId();
    }

    private void validateMarkAction(
            String action, CalloutView callout, Map<String, Object> attendance) {
        if (action.equals("ENTRADA")) {
            valid(
                    now().isBefore(callout.endAt()),
                    "El servicio terminó; solicita revisión si faltó registrar tu entrada.");
            valid(attendance.get(CHECK_IN) == null, "Ya registraste tu entrada.");
        } else
            valid(
                    action.equals("SALIDA")
                            && attendance.get(CHECK_IN) != null
                            && attendance.get("check_out") == null,
                    "Registra primero tu entrada; la salida no puede repetirse.");
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void confirm(UUID attendanceId, Confirmation request) {
        var attendance = attendanceRecords.find(attendanceId, false);
        var callout = services.locked(id(attendance, CALLOUT_ID));
        services.operationPermission(callout);
        ledger.ensureOpen(callout);
        var model =
                new Attendance(
                        attendanceId,
                        new ServiceWindow(callout.startAt(), callout.endAt(), callout.deadline()),
                        text(attendance, STATUS),
                        time(attendance, CHECK_IN),
                        ((Number) attendance.get("policy_version")).intValue(),
                        false,
                        CANCELADA.equals(callout.status()));
        double hours =
                model.confirm(
                        request.checkIn(), request.checkOut(), request.hours(), chief(), now());
        attendanceRecords.confirm(
                attendanceId,
                request.checkIn(),
                request.checkOut(),
                rounded(hours),
                actor().id(),
                request.observations());
        UUID volunteer = id(attendance, VOLUNTEER_ID);
        boolean reviewsApproved =
                approvePendingReviews(attendanceId, volunteer, hours, request.observations());
        if (!reviewsApproved)
            notifyUser(
                    volunteer,
                    "ASISTENCIA",
                    "Asistencia confirmada: " + hours + " h. " + callout.title(),
                    "/services?attendance=" + attendanceId);
        graduation.alertIfEligible(volunteer);
    }

    private boolean approvePendingReviews(
            UUID attendanceId, UUID volunteer, double hours, String observations) {
        boolean anyApproved = false;
        for (var review : attendanceReviews.reviews(attendanceId))
            if (PENDIENTE.equals(review.get(STATUS))) {
                anyApproved = true;
                UUID reviewId = id(review, "id");
                attendanceReviews.resolveReview(
                        new AttendanceReview(reviewId, PENDIENTE)
                                .resolve(true, observations, actor().id(), now()));
                notifyUser(
                        volunteer,
                        REVISION,
                        "Revisión de asistencia aprobada: " + hours + " h. " + observations,
                        REVIEW_LINK + reviewId);
            }
        return anyApproved;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void correction(UUID enrollmentId, Reason request) {
        var enrollment = ownEnrollment(enrollmentId, "Solo puedes solicitar revisión propia.");
        var callout = services.locked(id(enrollment, CALLOUT_ID));
        ledger.ensureOpen(callout);
        ensureConfirmedService(enrollment, callout, "No corresponde revisión de asistencia.");
        valid(!callout.startAt().isAfter(now()), "El servicio aún no comenzó.");
        attendanceRecords.correction(
                enrollmentId, actor().id(), callout.id(), reviewerOf(callout), request.reason());
        UUID attendanceId = id(attendanceRecords.byEnrollment(enrollmentId), "id");
        ensureNoPendingReview(attendanceId);
        UUID reviewId = UUID.randomUUID();
        attendanceReviews.createReview(
                reviewId, attendanceId, actor().id(), request.reason(), now());
        notifyReviewers(
                callout,
                userDirectory.userName(actor().id())
                        + " solicita revisión de asistencia en "
                        + callout.title(),
                "/callouts/" + callout.id() + "?attendance=" + attendanceId);
        notifyUser(
                actor().id(),
                REVISION,
                "Solicitud de revisión de asistencia recibida y pendiente de validación.",
                REVIEW_LINK + reviewId);
    }

    private void ensureNoPendingReview(UUID attendanceId) {
        valid(
                attendanceReviews.reviews(attendanceId).stream()
                        .noneMatch(review -> PENDIENTE.equals(review.get(STATUS))),
                "Ya hay una solicitud de revisión pendiente para esta asistencia.");
    }

    private void notifyReviewers(CalloutView callout, String message, String link) {
        var recipients = new LinkedHashSet<>(userDirectory.chiefs());
        if (callout.responsibleId() != null) recipients.add(callout.responsibleId());
        for (var recipient : recipients)
            if (!recipient.equals(actor().id())) notifyUser(recipient, REVISION, message, link);
    }

    public Map<String, Object> reviewRequest(UUID reviewId) {
        var review = attendanceReviews.review(reviewId, false);
        if (!chief() && !actor().id().equals(review.get(VOLUNTEER_ID)))
            services.operationPermission(callouts.snapshot(id(review, CALLOUT_ID), false));
        return review;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void rejectReview(UUID reviewId, Resolution resolution) {
        var initial = attendanceReviews.review(reviewId, false);
        var callout = services.locked(id(initial, CALLOUT_ID));
        services.operationPermission(callout);
        var review = attendanceReviews.review(reviewId, true);
        valid(
                !resolution.approved(),
                "Para aprobar confirma primero las marcas y horas de la asistencia.");
        attendanceReviews.resolveReview(
                new AttendanceReview(reviewId, text(review, STATUS))
                        .resolve(false, resolution.comment(), actor().id(), now()));
        notifyUser(
                id(review, VOLUNTEER_ID),
                REVISION,
                "Revisión de asistencia rechazada: " + resolution.comment(),
                REVIEW_LINK + reviewId);
    }
}
