package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.operations.application.AttendanceBalances.*;

import java.time.YearMonth;
import java.util.*;
import pe.cruzroja.convocatorias.shared.application.*;

/** Progreso y elegibilidad de graduación a partir del saldo neto de horas de cada mes. */
public class GraduationTracking extends UseCaseSupport implements GraduationEligibility {
    private final AttendanceBalances balances;
    private final MonthlyReportRepository monthlyReports;
    private final AttendanceDirectoryRepository userDirectory;
    private final GraduationService graduation;

    public GraduationTracking(
            AttendanceBalances balances,
            MonthlyReportRepository monthlyReports,
            AttendanceDirectoryRepository userDirectory,
            GraduationSettings settings,
            UseCaseEnvironment environment) {
        super(environment.context(), environment.notifications());
        this.balances = balances;
        this.monthlyReports = monthlyReports;
        this.userDirectory = userDirectory;
        this.graduation = new GraduationService(settings);
    }

    public Object progress() {
        if (chief()) return Map.of("applicable", false, "condition", JEFATURA, MONTHS, List.of());
        double earned = 0;
        double deductions = 0;
        int pending = 0;
        var details = new ArrayList<Map<String, Object>>();
        for (var month : monthlyReports.months(actor().id())) {
            if (actor().graduated() && month.getYear() != now().getYear()) continue;
            var row = balances.summary(actor().id(), YearMonth.from(month));
            details.add(row);
            earned += ((Number) row.get(EARNED)).doubleValue();
            deductions += ((Number) row.get(DEDUCTIONS)).doubleValue();
            pending += ((Number) row.get(PENDING)).intValue();
        }
        var graduationProgress =
                graduation.progress(
                        rounded(earned), rounded(deductions), pending, actor().graduated());
        boolean reachedTarget =
                !actor().graduated()
                        && graduationProgress.required() != null
                        && graduationProgress.balance() >= graduationProgress.required();
        if (reachedTarget) alertIfEligible(actor().id());
        return Map.of(
                "applicable",
                true,
                "progress",
                graduationProgress,
                "condition",
                actor().graduated() ? "GRADUADO" : "FORMACION",
                "target_period",
                actor().graduated() ? "ANUAL" : "ACUMULADO",
                "year",
                now().getYear(),
                "eligible_for_graduation",
                reachedTarget,
                MONTHS,
                details);
    }

    @Override
    public GraduationEligibility.Assessment assess(UUID user) {
        double balance = 0;
        for (var month : monthlyReports.months(user)) {
            var summary = balances.summary(user, YearMonth.from(month));
            balance += ((Number) summary.get(HOURS)).doubleValue();
        }
        return new GraduationEligibility.Assessment(
                rounded(balance), graduation.progress(0, 0, 0, false).required());
    }

    /** Avisa una sola vez a jefatura cuando un voluntario en formación alcanza la meta neta. */
    public void alertIfEligible(UUID user) {
        if (!userDirectory.trainingVolunteer(user)) return;
        var assessment = assess(user);
        if (!assessment.eligible()) return;
        for (var chief : userDirectory.chiefs()) {
            notifyChief(chief, user, assessment);
        }
    }

    private void notifyChief(UUID chief, UUID user, GraduationEligibility.Assessment assessment) {
        notifyOnce(
                chief,
                "GRADUACION:" + user + ":" + assessment.target(),
                "GRADUACION",
                userDirectory.userName(user)
                        + " alcanzó la meta neta de formación ("
                        + assessment.balance()
                        + " h). Revisa y valida su condición.",
                "/users?user=" + user);
    }
}
