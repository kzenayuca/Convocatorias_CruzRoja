package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.operations.application.AttendanceBalances.*;
import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.operations.application.AttendanceUseCases.Reason;
import pe.cruzroja.convocatorias.operations.application.AttendanceUseCases.Resolution;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Justificaciones de inasistencias y tardanzas: presentación, consulta y resolución. */
public class JustificationUseCases extends UseCaseSupport {
    private static final String CALLOUT_ID = "callout_id";
    private static final String VOLUNTEER_ID = "volunteer_id";
    private static final String STATUS = "status";
    private static final String START_AT = "start_at";
    private static final String END_AT = "end_at";
    private static final String CHECK_IN = "check_in";
    private static final String CANCELADA = "CANCELADA";
    private static final String JUSTIFICATION_TYPE = "JUSTIFICACION";
    private static final String JUSTIFICATION_LINK = "/justifications?request=";

    private final AttendanceRecordRepository attendanceRecords;
    private final JustificationRepository justificationRecords;
    private final AttendanceDirectoryRepository userDirectory;
    private final CalloutWorkflow services;
    private final MonthlyLedger ledger;
    private final ImageInspector images;
    private final GraduationTracking graduation;

    /** Persistence ports used to present and resolve justifications. */
    public record Repositories(
            AttendanceRecordRepository attendanceRecords,
            JustificationRepository justificationRecords,
            AttendanceDirectoryRepository userDirectory) {}

    public JustificationUseCases(
            Repositories repositories,
            CalloutWorkflow services,
            MonthlyLedger ledger,
            ImageInspector images,
            GraduationTracking graduation,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.attendanceRecords = repositories.attendanceRecords();
        this.justificationRecords = repositories.justificationRecords();
        this.userDirectory = repositories.userDirectory();
        this.services = services;
        this.ledger = ledger;
        this.images = images;
        this.graduation = graduation;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void justify(UUID attendanceId, Reason request) {
        justify(attendanceId, request, null);
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void justify(UUID attendanceId, Reason request, byte[] evidenceImage) {
        require(!chief(), "Jefatura no está sujeta a penalizaciones ni necesita justificarse.");
        var initial = attendanceRecords.find(attendanceId, false);
        var callout = services.locked(id(initial, CALLOUT_ID));
        var attendance = attendanceRecords.find(attendanceId, true);
        require(
                actor().id().equals(attendance.get(VOLUNTEER_ID)),
                "Solo puedes justificar tu asistencia.");
        valid(
                !time(callout, END_AT).isAfter(now()),
                "Presenta la justificación después del servicio.");
        ensurePenalized(attendance, callout);
        valid(
                ServiceRules.canJustify(time(callout, END_AT), now()),
                "El plazo para justificar ausencias o tardanzas vence 72 horas después de terminado el servicio.");
        valid(
                !CANCELADA.equals(callout.get(STATUS)),
                "Un servicio cancelado no genera penalizaciones.");
        var evidence = EvidenceFile.inspect(evidenceImage, images);
        UUID justificationId = UUID.randomUUID();
        justificationRecords.justify(
                justificationId,
                attendanceId,
                actor().id(),
                request.reason(),
                now(),
                false,
                time(attendance, CHECK_IN) == null ? "AUSENCIA" : "TARDANZA");
        justificationRecords.evidence(justificationId, evidence);
        notifyChiefsOfJustification(justificationId, callout);
    }

    /** Solo se justifica una inasistencia o una tardanza que realmente descuenta horas. */
    private static void ensurePenalized(
            Map<String, Object> attendance, Map<String, Object> callout) {
        valid(
                text(attendance, STATUS).equals("AUSENTE")
                        || ((Number) attendance.get("policy_version")).intValue() >= 2
                                && ServiceRules.tardyDeduction(
                                                time(callout, START_AT),
                                                time(callout, END_AT),
                                                time(attendance, CHECK_IN),
                                                false)
                                        > 0,
                "No hay inasistencia ni tardanza penalizable. Para otros errores solicita revisión.");
    }

    private void notifyChiefsOfJustification(UUID justificationId, Map<String, Object> callout) {
        var justification = justificationRecords.justification(justificationId, false);
        for (var chiefId : userDirectory.chiefs())
            notifyUser(
                    chiefId,
                    JUSTIFICATION_TYPE,
                    justification.get("name")
                            + " "
                            + justification.get("surnames")
                            + " presentó una justificación de "
                            + justification.get("kind")
                            + " en "
                            + callout.get("title"),
                    JUSTIFICATION_LINK + justificationId);
    }

    public List<Map<String, Object>> justifications() {
        var rows = justificationRecords.justifications(chief() ? null : actor().id());
        for (var justification : rows) {
            justification.put(
                    "month_closed", ledger.closed(YearMonth.from(time(justification, START_AT))));
            justification.put(
                    "history", justificationRecords.justificationHistory(id(justification, "id")));
        }
        return rows;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void resolve(UUID justificationId, Resolution resolution) {
        require(chief(), "Solo jefatura resuelve justificaciones.");
        var initial = justificationRecords.justification(justificationId, false);
        valid(
                !"REEMPLAZO".equals(initial.get("kind")),
                "Asigna el reemplazo desde la solicitud antes de aprobarla.");
        var callout = services.locked(id(initial, CALLOUT_ID));
        var justification = justificationRecords.justification(justificationId, true);
        var attendance = justificationRecords.justificationAttendance(justificationId);
        double deductionBefore = rounded(deduction(attendance));
        attendance.put("justification_status", resolution.approved() ? "APROBADA" : "RECHAZADA");
        double deductionAfter = rounded(deduction(attendance));
        var decision =
                new Justification(justificationId, text(justification, STATUS))
                        .resolve(
                                resolution.approved(),
                                resolution.comment(),
                                actor().id(),
                                now(),
                                deductionBefore,
                                deductionAfter);
        justificationRecords.decision(decision);
        UUID volunteer = id(justification, VOLUNTEER_ID);
        if (ledger.closed(callout) && decision.deductionDelta() != 0)
            justificationRecords.adjustment(
                    YearMonth.from(time(callout, START_AT)), volunteer, decision);
        notifyUser(
                volunteer,
                JUSTIFICATION_TYPE,
                "Justificación "
                        + (resolution.approved() ? "aprobada" : "rechazada")
                        + ": "
                        + resolution.comment(),
                JUSTIFICATION_LINK + justificationId);
        graduation.alertIfEligible(volunteer);
    }
}
