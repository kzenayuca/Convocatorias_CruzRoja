package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Cálculo de horas netas por mes y por año, compartido por graduación, reportes y cierre. */
public class AttendanceBalances {
    static final String EARNED = "earned";
    static final String HOURS = "hours";
    static final String PENDING = "pending";
    static final String DEDUCTIONS = "deductions";
    static final String ADJUSTMENT = "adjustment";
    static final String MONTH = "month";
    static final String CLOSED = "closed";
    static final String MONTHS = "months";
    static final String JEFATURA = "JEFATURA";
    private static final String STATUS = "status";
    private static final String START_AT = "start_at";
    private static final String END_AT = "end_at";
    private static final String CHECK_IN = "check_in";
    private static final String POLICY_VERSION = "policy_version";

    private final MonthlyReportRepository monthlyReports;
    private final AttendanceDirectoryRepository userDirectory;
    private final MonthlyLedger ledger;
    private final ExecutionContext context;

    public AttendanceBalances(
            MonthlyReportRepository monthlyReports,
            AttendanceDirectoryRepository userDirectory,
            MonthlyLedger ledger,
            ExecutionContext context) {
        this.monthlyReports = monthlyReports;
        this.userDirectory = userDirectory;
        this.ledger = ledger;
        this.context = context;
    }

    public Map<String, Object> summary(UUID user, YearMonth month) {
        boolean exempt = JEFATURA.equals(userDirectory.userRole(user));
        return ledger.closed(month)
                ? closedMonthSummary(user, month, exempt)
                : openMonthSummary(user, month, exempt);
    }

    /** Mes aprobado: parte de la foto guardada al cierre y suma los ajustes posteriores. */
    private Map<String, Object> closedMonthSummary(UUID user, YearMonth month, boolean exempt) {
        var snapshotRows = monthlyReports.snapshot(user, month);
        var result = new LinkedHashMap<String, Object>();
        result.putAll(
                snapshotRows.isEmpty()
                        ? Map.of(EARNED, 0, DEDUCTIONS, 0, HOURS, 0, PENDING, 0)
                        : snapshotRows.get(0));
        var balance =
                new MonthlyBalance(
                        ((Number) result.get(EARNED)).doubleValue(),
                        ((Number) result.get(DEDUCTIONS)).doubleValue(),
                        ((Number) result.get(HOURS)).doubleValue(),
                        monthlyReports.deductionDelta(user, month),
                        exempt);
        result.put("original_hours", balance.originalHours());
        result.put("original_deductions", balance.originalDeduction());
        result.put(ADJUSTMENT, balance.adjustment());
        result.put(DEDUCTIONS, balance.deductions());
        result.put(HOURS, balance.hours());
        result.put(MONTH, month.toString());
        result.put(CLOSED, true);
        return result;
    }

    /** Mes en curso: calcula horas, descuentos y pendientes a partir de las asistencias. */
    private Map<String, Object> openMonthSummary(UUID user, YearMonth month, boolean exempt) {
        var actor = context.actor();
        UUID responsible = !actor.chief() && !user.equals(actor.id()) ? actor.id() : null;
        var monthAttendances = monthlyReports.monthlyRecords(user, month, responsible);
        double earned = 0;
        double deductions = 0;
        int pending = 0;
        for (var attendance : monthAttendances) {
            if (text(attendance, STATUS).equals("CONFIRMADA")
                    && attendance.get("approved_hours") != null)
                earned += ((Number) attendance.get("approved_hours")).doubleValue();
            if (!exempt) deductions += deduction(attendance);
            if (Set.of("PENDIENTE_REVISION", "INCOMPLETA").contains(text(attendance, STATUS)))
                pending++;
        }
        return Map.of(
                MONTH,
                month.toString(),
                EARNED,
                rounded(earned),
                DEDUCTIONS,
                rounded(deductions),
                HOURS,
                rounded(earned - deductions),
                PENDING,
                pending);
    }

    public Map<String, Object> yearly(UUID user, int year) {
        valid(year >= 1900 && year <= 9999, "Año de reporte no válido.");
        double earned = 0;
        double deductions = 0;
        double hours = 0;
        double adjustment = 0;
        int pending = 0;
        var months = new ArrayList<Map<String, Object>>();
        for (int monthNumber = 1; monthNumber <= 12; monthNumber++) {
            var row = summary(user, YearMonth.of(year, monthNumber));
            months.add(row);
            earned += ((Number) row.get(EARNED)).doubleValue();
            deductions += ((Number) row.get(DEDUCTIONS)).doubleValue();
            hours += ((Number) row.get(HOURS)).doubleValue();
            pending += ((Number) row.get(PENDING)).intValue();
            adjustment += ((Number) row.getOrDefault(ADJUSTMENT, 0)).doubleValue();
        }
        return Map.of(
                "year",
                year,
                EARNED,
                rounded(earned),
                DEDUCTIONS,
                rounded(deductions),
                HOURS,
                rounded(hours),
                ADJUSTMENT,
                rounded(adjustment),
                PENDING,
                pending,
                MONTHS,
                months);
    }

    static double rounded(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    /** Descuento de una asistencia según su estado, su política y la justificación aprobada. */
    static double deduction(Map<String, Object> attendance) {
        boolean absent = text(attendance, STATUS).equals("AUSENTE");
        boolean approved =
                "APROBADA".equals(attendance.get("justification_status"))
                        && Objects.equals(
                                attendance.get("justification_kind"),
                                absent ? "AUSENCIA" : "TARDANZA");
        return new Attendance(
                        id(attendance, "id"),
                        new ServiceWindow(
                                time(attendance, START_AT),
                                time(attendance, END_AT),
                                time(attendance, START_AT)),
                        text(attendance, STATUS),
                        time(attendance, CHECK_IN),
                        ((Number) attendance.get(POLICY_VERSION)).intValue(),
                        JEFATURA.equals(attendance.get("volunteer_role")),
                        "CANCELADA".equals(attendance.get("callout_status")))
                .deduction(approved);
    }
}
