package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.shared.application.*;

/**
 * Pruebas de caracterización de horas, graduación, reportes y cierre mensual de asistencia. Fijan
 * el comportamiento actual antes de separar esas responsabilidades (issue #116).
 */
class AttendanceHoursAndClosureTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 10, 9, 0);
    private static final YearMonth CURRENT = YearMonth.of(2030, 1);
    private static final YearMonth PREVIOUS = YearMonth.of(2029, 12);

    private final UUID volunteer = UUID.randomUUID();
    private final UUID chief = UUID.randomUUID();

    private ExecutionContext context;
    private NotificationPublisher notifications;
    private MonthlyReportRepository monthlyReports;
    private AttendanceDirectoryRepository userDirectory;
    private MonthlyLedger ledger;
    private ServiceMaintenance maintenance;
    private GraduationSettings settings;

    private AttendanceUseCases hours;
    private AttendanceUseCases reports;
    private AttendanceUseCases closure;
    private AttendanceUseCases graduation;

    @BeforeEach
    void setUp() {
        context = mock(ExecutionContext.class);
        notifications = mock(NotificationPublisher.class);
        monthlyReports = mock(MonthlyReportRepository.class);
        userDirectory = mock(AttendanceDirectoryRepository.class);
        ledger = mock(MonthlyLedger.class);
        maintenance = mock(ServiceMaintenance.class);
        settings = mock(GraduationSettings.class);
        actingAs(volunteer, "VOLUNTARIO");
        when(context.now()).thenReturn(NOW);
        when(userDirectory.userRole(volunteer)).thenReturn("VOLUNTARIO");
        when(userDirectory.userRole(chief)).thenReturn("JEFATURA");
        when(userDirectory.chiefs()).thenReturn(List.of(chief));

        var useCases =
                new AttendanceUseCases(
                        new AttendanceUseCases.Repositories(
                                mock(AttendanceRecordRepository.class),
                                mock(AttendanceReviewRepository.class),
                                mock(JustificationRepository.class),
                                monthlyReports,
                                userDirectory,
                                mock(EnrollmentRepository.class),
                                mock(CalloutRepository.class)),
                        mock(CalloutWorkflow.class),
                        maintenance,
                        ledger,
                        settings,
                        mock(ImageInspector.class),
                        new UseCaseEnvironment(context, notifications));
        hours = useCases;
        reports = useCases;
        closure = useCases;
        graduation = useCases;
    }

    private void actingAs(UUID user, String role) {
        when(context.actor()).thenReturn(new Actor(user, role, false));
    }

    private static Map<String, Object> attendance(String status, double hours, Double approved) {
        var start = LocalDateTime.of(2030, 1, 5, 8, 0);
        var row = new HashMap<String, Object>();
        row.put("id", UUID.randomUUID());
        row.put("status", status);
        row.put("start_at", start);
        row.put("end_at", start.plusMinutes((long) (hours * 60)));
        row.put("check_in", status.equals("AUSENTE") ? null : start);
        row.put("approved_hours", approved);
        row.put("policy_version", 2);
        row.put("callout_status", "CERRADA");
        return row;
    }

    // ---------- horas del mes ----------

    @Test
    void hours_mesAbierto_sumaHorasConfirmadasDescuentaAusenciasYCuentaPendientes() {
        when(monthlyReports.monthlyRecords(volunteer, CURRENT, null))
                .thenReturn(
                        List.of(
                                attendance("CONFIRMADA", 4, 4.0),
                                attendance("AUSENTE", 3, null),
                                attendance("PENDIENTE_REVISION", 2, null)));

        var summary = hours.hours("2030-01");

        assertEquals("2030-01", summary.get("month"));
        assertEquals(4.0, summary.get("earned"));
        assertEquals(6.0, summary.get("deductions"));
        assertEquals(-2.0, summary.get("hours"));
        assertEquals(1, summary.get("pending"));
    }

    @Test
    void hours_mesAprobado_parteDeLaFotoYSumaLosAjustesPosteriores() {
        when(ledger.closed(PREVIOUS)).thenReturn(true);
        when(monthlyReports.snapshot(volunteer, PREVIOUS))
                .thenReturn(
                        List.of(Map.of("earned", 10, "deductions", 6, "hours", 4, "pending", 0)));
        when(monthlyReports.deductionDelta(volunteer, PREVIOUS)).thenReturn(-6.0);

        var summary = hours.hours("2029-12");

        assertEquals(true, summary.get("closed"));
        assertEquals(4.0, summary.get("original_hours"));
        assertEquals(6.0, summary.get("adjustment"));
        assertEquals(0.0, summary.get("deductions"));
        assertEquals(10.0, summary.get("hours"));
        verify(monthlyReports, never()).monthlyRecords(any(), any(), any());
    }

    @Test
    void hours_jefatura_noAcumulaDescuentos() {
        actingAs(chief, "JEFATURA");
        when(monthlyReports.monthlyRecords(chief, CURRENT, null))
                .thenReturn(
                        List.of(attendance("CONFIRMADA", 5, 5.0), attendance("AUSENTE", 3, null)));

        var summary = hours.hours("2030-01");

        assertEquals(0.0, summary.get("deductions"));
        assertEquals(5.0, summary.get("hours"));
    }

    // ---------- graduación ----------

    @Test
    void assess_sumaElSaldoNetoDeMesesAprobadosYAbiertos() {
        when(settings.requiredHours(false)).thenReturn(10.0);
        when(monthlyReports.months(volunteer))
                .thenReturn(List.of(LocalDate.of(2029, 12, 1), LocalDate.of(2030, 1, 1)));
        when(ledger.closed(PREVIOUS)).thenReturn(true);
        when(monthlyReports.snapshot(volunteer, PREVIOUS))
                .thenReturn(
                        List.of(Map.of("earned", 4, "deductions", 0, "hours", 4, "pending", 0)));
        when(monthlyReports.monthlyRecords(volunteer, CURRENT, null))
                .thenReturn(List.of(attendance("CONFIRMADA", 3, 3.0)));

        var assessment = graduation.assess(volunteer);

        assertEquals(7.0, assessment.balance());
        assertEquals(10.0, assessment.target());
        assertFalse(assessment.eligible());
    }

    @Test
    void progress_voluntarioQueAlcanzaLaMeta_avisaAJefaturaUnaSolaVez() {
        when(settings.requiredHours(false)).thenReturn(4.0);
        when(userDirectory.trainingVolunteer(volunteer)).thenReturn(true);
        when(monthlyReports.months(volunteer)).thenReturn(List.of(LocalDate.of(2030, 1, 1)));
        when(monthlyReports.monthlyRecords(volunteer, CURRENT, null))
                .thenReturn(List.of(attendance("CONFIRMADA", 4, 4.0)));

        var progress = (Map<?, ?>) graduation.progress();

        assertEquals(true, progress.get("eligible_for_graduation"));
        assertEquals("ACUMULADO", progress.get("target_period"));
        verify(notifications)
                .publishOnce(
                        eq(chief),
                        eq("GRADUACION:" + volunteer + ":4.0"),
                        eq("GRADUACION"),
                        contains("meta neta"),
                        eq("/users?user=" + volunteer));
    }

    // ---------- reportes ----------

    @Test
    void annualReport_excluyeAJefaturaDelReporteDeVoluntarios() {
        actingAs(chief, "JEFATURA");
        when(userDirectory.users())
                .thenReturn(
                        List.of(
                                Map.of("id", volunteer, "name", "Ana", "role", "VOLUNTARIO"),
                                Map.of("id", chief, "name", "Jefa", "role", "JEFATURA")));

        var rows = reports.annualReport(2030);

        assertEquals(1, rows.size());
        assertEquals("Ana", rows.get(0).get("name"));
        assertEquals(12, ((List<?>) rows.get(0).get("months")).size());
    }

    @Test
    void personalMonthPdf_resumeElSaldoDelMes() {
        when(monthlyReports.monthlyRecords(volunteer, CURRENT, null))
                .thenReturn(List.of(attendance("CONFIRMADA", 4, 4.0)));

        var pdf = reports.personalMonthPdf("2030-01");

        assertEquals("mis-horas-2030-01.pdf", pdf.filename());
        assertTrue(pdf.lines().contains("Saldo neto: 4.0 h"));
    }

    // ---------- cierre mensual ----------

    @Test
    void reportStatus_mesSinAprobarDespuesDelDiaTres_quedaVencido() {
        actingAs(chief, "JEFATURA");

        var status = closure.reportStatus("2029-12");

        assertEquals("EN_CURSO", status.get("status"));
        assertEquals("2030-01-03", status.get("due"));
        assertEquals(true, status.get("overdue"));
    }

    @Test
    void approve_mesQueNoTermino_rechazaSinBloquearNada() {
        actingAs(chief, "JEFATURA");

        assertThrows(IllegalArgumentException.class, () -> closure.approve("2030-01"));
        verifyNoInteractions(maintenance, monthlyReports);
    }

    @Test
    void approve_conServiciosSinTerminar_noGuardaFotosNiAprueba() {
        actingAs(chief, "JEFATURA");
        when(monthlyReports.unfinished(PREVIOUS, NOW)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> closure.approve("2029-12"));
        verify(monthlyReports, never()).saveSnapshot(any(), any(), any(), anyMap());
        verify(monthlyReports, never()).approve(any(), any(), any());
    }

    @Test
    void approve_guardaLaFotoDeCadaUsuarioYPublicaElReporte() {
        actingAs(chief, "JEFATURA");
        when(userDirectory.users())
                .thenReturn(List.of(Map.of("id", volunteer, "name", "Ana", "role", "VOLUNTARIO")));

        closure.approve("2029-12");

        var order = inOrder(maintenance, monthlyReports);
        order.verify(maintenance).runMaintenance();
        order.verify(monthlyReports).lockMonthlyCallouts(PREVIOUS);
        order.verify(monthlyReports).lockReport(PREVIOUS);
        order.verify(monthlyReports).saveSnapshot(eq(PREVIOUS), eq(volunteer), eq("Ana"), anyMap());
        order.verify(monthlyReports).approve(PREVIOUS, chief, NOW);
        verify(notifications)
                .publish(
                        eq(volunteer),
                        eq("REPORTE"),
                        contains("aprobado"),
                        eq("/services?month=2029-12"));
    }
}
