package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.operations.application.AttendanceBalances.*;
import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Cierre mensual: estado del reporte y aprobación con la foto de saldos de cada usuario. */
public class MonthlyClosureUseCases extends UseCaseSupport {
    private static final String STATUS = "status";

    private final AttendanceBalances balances;
    private final MonthlyReportRepository monthlyReports;
    private final AttendanceDirectoryRepository userDirectory;
    private final ServiceMaintenance maintenance;
    private final MonthlyLedger ledger;

    public MonthlyClosureUseCases(
            AttendanceBalances balances,
            MonthlyReportRepository monthlyReports,
            AttendanceDirectoryRepository userDirectory,
            ServiceMaintenance maintenance,
            MonthlyLedger ledger,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.balances = balances;
        this.monthlyReports = monthlyReports;
        this.userDirectory = userDirectory;
        this.maintenance = maintenance;
        this.ledger = ledger;
    }

    public Map<String, Object> reportStatus(String month) {
        require(chief(), "Solo jefatura gestiona cierres mensuales.");
        var parsed = YearMonth.parse(month);
        var rows = monthlyReports.reportStatus(parsed);
        var row = new LinkedHashMap<String, Object>();
        row.put(STATUS, rows.isEmpty() ? "EN_CURSO" : rows.get(0).get(STATUS));
        row.put("approved_at", rows.isEmpty() ? null : rows.get(0).get("approved_at"));
        row.put("due", parsed.plusMonths(1).atDay(3).toString());
        row.put(
                "overdue",
                now().toLocalDate().isAfter(parsed.plusMonths(1).atDay(3))
                        && !ledger.closed(parsed));
        return row;
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void approve(String month) {
        require(chief(), "Solo jefatura aprueba el reporte mensual.");
        var parsed = YearMonth.parse(month);
        valid(parsed.isBefore(YearMonth.from(now())), "El mes todavía no terminó.");
        maintenance.runMaintenance();
        monthlyReports.lockMonthlyCallouts(parsed);
        valid(
                !monthlyReports.unfinished(parsed, now()),
                "Hay servicios del mes que todavía no terminaron. Espera a su finalización para aprobar.");
        monthlyReports.lockReport(parsed);
        valid(!ledger.closed(parsed), "El reporte ya está aprobado y no se puede volver a cerrar.");
        for (var user : userDirectory.users()) {
            var monthSummary = balances.summary(id(user, "id"), parsed);
            monthlyReports.saveSnapshot(parsed, id(user, "id"), text(user, "name"), monthSummary);
            notifyUser(
                    id(user, "id"),
                    "REPORTE",
                    "Reporte de "
                            + parsed
                            + " aprobado y publicado. Saldo: "
                            + monthSummary.get(HOURS)
                            + " h.",
                    JEFATURA.equals(user.get("role"))
                            ? "/reports?month=" + parsed
                            : "/services?month=" + parsed);
        }
        monthlyReports.approve(parsed, actor().id(), now());
    }
}
