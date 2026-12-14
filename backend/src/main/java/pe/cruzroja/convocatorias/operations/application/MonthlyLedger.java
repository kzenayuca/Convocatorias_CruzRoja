package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.*;
import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.time.*;
import java.util.Map;

/** Se consulta después de bloquear la convocatoria. Aprobar bloquea primero todas las del mes. */
public class MonthlyLedger {
    public boolean closed(CalloutView callout) {
        return repository.closed(YearMonth.from(callout.startAt()));
    }

    public void ensureOpen(CalloutView callout) {
        valid(
                !closed(callout),
                "El mes ya fue aprobado y no admite cambios de asistencia. Las justificaciones se registran como ajustes auditados.");
    }

    private final MonthlyReportClosureRepository repository;

    public MonthlyLedger(MonthlyReportClosureRepository repository) {
        this.repository = repository;
    }

    public boolean closed(Map<String, Object> c) {
        return closed(YearMonth.from(time(c, "start_at")));
    }

    public boolean closed(YearMonth month) {
        return repository.closed(month);
    }

    public void ensureOpen(Map<String, Object> c) {
        valid(
                !closed(c),
                "El mes ya fue aprobado y no admite cambios de asistencia. Las justificaciones se registran como ajustes auditados.");
    }
}
