package pe.cruzroja.convocatorias.operations.web;

import io.swagger.v3.oas.annotations.Operation;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.application.AttendanceUseCases.*;
import pe.cruzroja.convocatorias.shared.web.PdfDocument;

@RestController
@RequestMapping("/api/v1")
public class AttendanceController {
    private final AttendanceUseCases useCases;
    private final JustificationUseCases justifications;
    private final AttendanceReportUseCases reports;
    private final MonthlyClosureUseCases closure;
    private final GraduationTracking graduation;

    public AttendanceController(
            AttendanceUseCases useCases,
            JustificationUseCases justifications,
            AttendanceReportUseCases reports,
            MonthlyClosureUseCases closure,
            GraduationTracking graduation) {
        this.useCases = useCases;
        this.justifications = justifications;
        this.reports = reports;
        this.closure = closure;
        this.graduation = graduation;
    }

    @GetMapping("/attendance")
    @Operation(summary = "Consultar mi asistencia")
    public List<Map<String, Object>> mine() {
        return useCases.mine();
    }

    @GetMapping("/callouts/{id}/attendance")
    @Operation(summary = "Consultar asistencia del equipo")
    public List<Map<String, Object>> team(@PathVariable UUID id) {
        return useCases.team(id);
    }

    @PostMapping("/enrollments/{id}/mark")
    @Operation(summary = "Registrar una marca de asistencia")
    public void mark(@PathVariable UUID id, @RequestBody Mark r) {
        useCases.mark(id, r);
    }

    @PostMapping("/attendance/{id}/confirm")
    @Operation(summary = "Confirmar asistencia")
    public void confirm(@PathVariable UUID id, @RequestBody Confirmation r) {
        useCases.confirm(id, r);
    }

    @PostMapping("/enrollments/{id}/correction")
    @Operation(summary = "Solicitar corrección de asistencia")
    public void correction(@PathVariable UUID id, @RequestBody Reason r) {
        useCases.correction(id, r);
    }

    @GetMapping("/attendance-reviews/{id}")
    @Operation(summary = "Consultar una solicitud de revisión de asistencia")
    public Map<String, Object> reviewRequest(@PathVariable UUID id) {
        return useCases.reviewRequest(id);
    }

    @PostMapping("/attendance-reviews/{id}/resolve")
    @Operation(summary = "Resolver una revisión de asistencia")
    public void rejectReview(@PathVariable UUID id, @RequestBody Resolution r) {
        useCases.rejectReview(id, r);
    }

    @PostMapping(value = "/attendance/{id}/justifications", consumes = "application/json")
    @Operation(
            summary = "Justificar una asistencia",
            description = "Acepta JSON o multipart con evidencia JPG/PNG opcional de máximo 10 MB.")
    public void justify(@PathVariable UUID id, @RequestBody Reason r) {
        justifications.justify(id, r);
    }

    @PostMapping(value = "/attendance/{id}/justifications", consumes = "multipart/form-data")
    @Operation(
            summary = "Justificar una asistencia",
            description = "Acepta JSON o multipart con evidencia JPG/PNG opcional de máximo 10 MB.")
    public void justifyFile(
            @PathVariable UUID id,
            @RequestParam String reason,
            @RequestParam(required = false) org.springframework.web.multipart.MultipartFile file)
            throws java.io.IOException {
        justifications.justify(
                id, new Reason(reason), JustificationsController.bytes(file).orElse(null));
    }

    @GetMapping("/justifications")
    @Operation(summary = "Consultar justificaciones visibles para mi cuenta")
    public List<Map<String, Object>> justifications() {
        return justifications.justifications();
    }

    @PostMapping("/justifications/{id}/resolve")
    @Operation(summary = "Resolver una justificación de asistencia")
    public void resolve(@PathVariable UUID id, @RequestBody Resolution r) {
        justifications.resolve(id, r);
    }

    @GetMapping("/attendance/hours")
    @Operation(summary = "Consultar mis horas del mes")
    public Map<String, Object> hours(@RequestParam(required = false) String month) {
        return reports.hours(month);
    }

    @GetMapping("/attendance/progress")
    @Operation(summary = "Consultar mi progreso de graduación")
    public Object progress() {
        return graduation.progress();
    }

    @GetMapping("/reports")
    @Operation(summary = "Consultar reporte mensual de horas")
    public List<Map<String, Object>> reports(@RequestParam String month) {
        return reports.report(month);
    }

    @GetMapping("/reports/status")
    @Operation(summary = "Consultar estado del cierre mensual")
    public Map<String, Object> status(@RequestParam String month) {
        return closure.reportStatus(month);
    }

    @PostMapping("/reports/approve")
    @Operation(summary = "Aprobar cierre mensual")
    public void approve(@RequestParam String month) {
        closure.approve(month);
    }

    @GetMapping("/reports/pdf")
    @Operation(summary = "Descargar reporte mensual en PDF")
    public org.springframework.http.ResponseEntity<byte[]> pdf(@RequestParam String month)
            throws java.io.IOException {
        return PdfDocument.download(reports.reportPdf(month));
    }

    @GetMapping("/reports/annual")
    @Operation(summary = "Consultar reporte anual")
    public List<Map<String, Object>> annual(@RequestParam int year) {
        return reports.annualReport(year);
    }

    @GetMapping("/reports/annual/pdf")
    @Operation(summary = "Descargar reporte anual en PDF")
    public org.springframework.http.ResponseEntity<byte[]> annualPdf(@RequestParam int year)
            throws java.io.IOException {
        return PdfDocument.download(reports.annualPdf(year));
    }

    @GetMapping("/attendance/year")
    @Operation(summary = "Consultar mis horas del año")
    public Map<String, Object> personalYear(@RequestParam int year) {
        return reports.personalYear(year);
    }

    @GetMapping("/attendance/year/pdf")
    @Operation(summary = "Descargar mis horas anuales en PDF")
    public org.springframework.http.ResponseEntity<byte[]> personalYearPdf(@RequestParam int year)
            throws java.io.IOException {
        return PdfDocument.download(reports.personalYearPdf(year));
    }

    @GetMapping("/attendance/hours/pdf")
    @Operation(summary = "Descargar mis horas mensuales en PDF")
    public org.springframework.http.ResponseEntity<byte[]> personalMonthPdf(
            @RequestParam String month) throws java.io.IOException {
        return PdfDocument.download(reports.personalMonthPdf(month));
    }
}
