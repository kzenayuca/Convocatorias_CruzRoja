package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.operations.application.AttendanceBalances.*;
import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Consultas de horas y reportes mensuales y anuales, en pantalla y en PDF. */
public class AttendanceReportUseCases extends UseCaseSupport {
    private static final String DEDUCTIONS_LABEL = " h | Deducciones: ";

    private final AttendanceBalances balances;
    private final MonthlyReportRepository monthlyReports;
    private final AttendanceDirectoryRepository userDirectory;
    private final MonthlyLedger ledger;

    public AttendanceReportUseCases(
            AttendanceBalances balances,
            MonthlyReportRepository monthlyReports,
            AttendanceDirectoryRepository userDirectory,
            MonthlyLedger ledger,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.balances = balances;
        this.monthlyReports = monthlyReports;
        this.userDirectory = userDirectory;
        this.ledger = ledger;
    }

    public Map<String, Object> hours(String month) {
        return balances.summary(
                actor().id(), month == null ? YearMonth.from(now()) : YearMonth.parse(month));
    }

    public List<Map<String, Object>> report(String month) {
        require(chief(), "Solo jefatura consulta el reporte general.");
        var parsed = YearMonth.parse(month);
        return (ledger.closed(parsed) ? monthlyReports.reportUsers(parsed) : userDirectory.users())
                .stream()
                        .map(
                                user -> {
                                    var row = new LinkedHashMap<String, Object>(user);
                                    row.putAll(balances.summary(id(user, "id"), parsed));
                                    return (Map<String, Object>) row;
                                })
                        .toList();
    }

    public Map<String, Object> personalYear(int year) {
        require(!chief(), "Jefatura consulta los reportes generales.");
        return balances.yearly(actor().id(), year);
    }

    public List<Map<String, Object>> annualReport(int year) {
        require(chief(), "Solo Jefatura consulta el reporte anual de todos los voluntarios.");
        valid(year >= 1900 && year <= 9999, "Año no válido.");
        return userDirectory.users().stream()
                .filter(user -> !JEFATURA.equals(user.get("role")))
                .map(
                        user -> {
                            var row = new LinkedHashMap<String, Object>(user);
                            row.putAll(balances.yearly(id(user, "id"), year));
                            return (Map<String, Object>) row;
                        })
                .toList();
    }

    private List<String> annualLines(Map<String, Object> row) {
        var lines = new ArrayList<String>();
        lines.add(
                "Total anual: reconocidas "
                        + row.get(EARNED)
                        + DEDUCTIONS_LABEL
                        + row.get(DEDUCTIONS)
                        + " h | Saldo neto: "
                        + row.get(HOURS)
                        + " h | Pendientes: "
                        + row.get(PENDING));
        @SuppressWarnings("unchecked")
        var months = (List<Map<String, Object>>) row.get(MONTHS);
        for (var month : months) {
            lines.add(
                    month.get(MONTH)
                            + " | Reconocidas: "
                            + month.get(EARNED)
                            + DEDUCTIONS_LABEL
                            + month.get(DEDUCTIONS)
                            + " h | Saldo: "
                            + month.get(HOURS)
                            + " h"
                            + (Boolean.TRUE.equals(month.get(CLOSED))
                                    ? " | Mes aprobado | Ajuste posterior: "
                                            + month.get(ADJUSTMENT)
                                            + " h"
                                    : " | Sin cierre aprobado"));
        }
        return lines;
    }

    public Document annualPdf(int year) {
        var lines = new ArrayList<String>();
        for (var row : annualReport(year)) {
            lines.add(text(row, "name"));
            lines.addAll(annualLines(row));
            lines.add("");
        }
        return new Document(
                "reporte-anual-" + year + ".pdf", "Reporte anual enero-diciembre - " + year, lines);
    }

    public Document personalYearPdf(int year) {
        return new Document(
                "mis-horas-" + year + ".pdf",
                "Mis horas - " + year,
                annualLines(personalYear(year)));
    }

    public Document personalMonthPdf(String month) {
        require(!chief(), "Jefatura consulta los reportes generales.");
        var row = hours(month);
        return new Document(
                "mis-horas-" + row.get(MONTH) + ".pdf",
                "Mis horas - " + row.get(MONTH),
                List.of(
                        "Reconocidas: " + row.get(EARNED) + " h",
                        "Deducciones: " + row.get(DEDUCTIONS) + " h",
                        "Saldo neto: " + row.get(HOURS) + " h",
                        "Pendientes: " + row.get(PENDING),
                        "Ajustes posteriores al cierre: "
                                + row.getOrDefault(ADJUSTMENT, 0)
                                + " h"));
    }

    public Document reportPdf(String month) {
        var lines = new ArrayList<String>();
        for (var row : report(month)) {
            lines.add(
                    row.get("name")
                            + " | Reconocidas: "
                            + row.get(EARNED)
                            + DEDUCTIONS_LABEL
                            + row.get(DEDUCTIONS)
                            + " h | Saldo: "
                            + row.get(HOURS)
                            + " h | Pendientes: "
                            + row.get(PENDING));
            if (Boolean.TRUE.equals(row.get(CLOSED)))
                lines.add(
                        "Cierre original: "
                                + row.get("original_hours")
                                + " h | Ajustes posteriores: "
                                + row.get(ADJUSTMENT)
                                + " h");
        }
        return new Document(
                "reporte-" + YearMonth.parse(month) + ".pdf", "Reporte mensual - " + month, lines);
    }
}
