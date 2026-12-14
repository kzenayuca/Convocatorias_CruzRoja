package pe.cruzroja.convocatorias.operations.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import pe.cruzroja.convocatorias.operations.application.CalloutPage;
import pe.cruzroja.convocatorias.operations.application.CalloutQuery;
import pe.cruzroja.convocatorias.operations.application.ResponsibleManagement.Responsible;
import pe.cruzroja.convocatorias.operations.application.ResponsibleManagement.ResponsibleChange;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases.Callout;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases.CalloutSearch;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases.Review;
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases.Status;
import pe.cruzroja.convocatorias.operations.domain.CalloutAction;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.ServiceWindow;
import pe.cruzroja.convocatorias.operations.domain.TeamCapacity;
import pe.cruzroja.convocatorias.shared.web.PdfDocument;

@RestController
@RequestMapping("/api/v1")
public class ServicesController {
    public record CalloutRequest(
            String title,
            String description,
            LocalDateTime start,
            LocalDateTime end,
            LocalDateTime deadline,
            String location,
            String requirements,
            Integer totalVolunteers,
            int radioSlots,
            int pilotSlots,
            String kind,
            String area,
            String code,
            String serviceType,
            int graduateSlots,
            String category) {
        public Callout toCommand() {
            if (totalVolunteers == null || totalVolunteers < 1 || totalVolunteers > 10000)
                throw new IllegalArgumentException("Total no válido.");
            var capacity = new TeamCapacity(totalVolunteers, graduateSlots, radioSlots, pilotSlots);
            var window = new ServiceWindow(start, end, deadline);
            return new Callout(
                    title,
                    description,
                    window,
                    location,
                    requirements,
                    capacity,
                    kind,
                    area,
                    code,
                    serviceType,
                    category);
        }
    }

    public record StatusRequest(String status) {}

    public record OperationRequest(String action, String observations) {}

    private final ServicesUseCases useCases;

    public ServicesController(ServicesUseCases useCases) {
        this.useCases = useCases;
    }

    /**
     * Listado paginado. {@code q} busca en código, título, tipo y lugar; {@code statuses} agrega
     * las convocatorias cuyo estado coincide con la etiqueta buscada en el cliente.
     */
    @GetMapping("/callouts")
    @Operation(
            summary = "Listar convocatorias con paginación y filtros",
            description =
                    "La visibilidad depende del rol, habilitación, ciclo anual y horario. Los estados del filtro son valores del dominio, no etiquetas de presentación.")
    public CalloutPage<CalloutResponse> callouts(
            @RequestParam(defaultValue = "false") boolean history,
            @Parameter(description = "Página desde cero.") @RequestParam(defaultValue = "0")
                    int page,
            @Parameter(description = "Tamaño de página entre 1 y 100.")
                    @RequestParam(defaultValue = "" + CalloutQuery.DEFAULT_SIZE)
                    int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> statuses) {
        var parsed = new LinkedHashSet<CalloutStatus>();
        if (statuses != null)
            for (var status : statuses)
                if (!status.isBlank()) parsed.add(CalloutStatus.parse(status.trim()));
        var result = useCases.callouts(new CalloutSearch(history, q, parsed, page, size));
        return result.withItems(result.items().stream().map(CalloutResponse::from).toList());
    }

    @GetMapping("/callouts/{id}")
    @Operation(summary = "Consultar detalle de una convocatoria")
    public CalloutResponse detail(@PathVariable UUID id) {
        return CalloutResponse.from(useCases.detail(id));
    }

    @PostMapping("/callouts")
    @Operation(
            summary = "Crear un borrador de convocatoria",
            description = "Solo jefatura. Devuelve el id generado.")
    public Map<String, UUID> create(@RequestBody CalloutRequest r) {
        return useCases.create(r.toCommand());
    }

    @PutMapping("/callouts/{id}")
    @Operation(summary = "Editar una convocatoria")
    public void edit(@PathVariable UUID id, @RequestBody CalloutRequest r) {
        useCases.edit(id, r.toCommand());
    }

    @PostMapping("/callouts/{id}/status")
    @Operation(summary = "Cambiar el estado de una convocatoria")
    public void status(@PathVariable UUID id, @RequestBody StatusRequest r) {
        useCases.status(id, new Status(CalloutStatus.parse(r.status())));
    }

    @GetMapping("/enrollments")
    @Operation(summary = "Consultar mis inscripciones")
    public List<Map<String, Object>> mine() {
        return useCases.mine();
    }

    @GetMapping("/callouts/{id}/enrollments")
    @Operation(summary = "Consultar inscripciones de una convocatoria")
    public List<Map<String, Object>> applicants(@PathVariable UUID id) {
        return useCases.applicants(id);
    }

    @PostMapping("/enrollments/{id}/review")
    @Operation(summary = "Revisar una inscripción")
    public void review(@PathVariable UUID id, @RequestBody Review r) {
        useCases.review(id, r);
    }

    @PostMapping("/callouts/{id}/operation")
    @Operation(summary = "Registrar una acción operativa")
    public void operation(@PathVariable UUID id, @RequestBody OperationRequest r) {
        useCases.operation(
                id,
                new ServicesUseCases.Operation(CalloutAction.parse(r.action()), r.observations()));
    }

    @PostMapping(value = "/callouts/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Adjuntar foto del equipo",
            description =
                    "Archivo JPG/PNG de máximo 10 MB; requiere permisos sobre la convocatoria.")
    public void photo(@PathVariable UUID id, @RequestParam MultipartFile file)
            throws java.io.IOException {
        if (file.getSize() > 10L * 1024 * 1024)
            throw new org.springframework.web.multipart.MaxUploadSizeExceededException(
                    10L * 1024 * 1024);
        useCases.photo(id, file.getBytes());
    }

    @GetMapping("/callouts/{id}/photo")
    @Operation(summary = "Obtener foto privada del equipo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        var p = useCases.photo(id);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .contentType(MediaType.parseMediaType(p.type()))
                .body(p.bytes());
    }

    @GetMapping("/service-codes")
    @Operation(summary = "Consultar códigos de servicio")
    public List<Map<String, Object>> codes() {
        return useCases.codes();
    }

    @GetMapping("/callouts/{id}/responsible-candidates")
    @Operation(summary = "Consultar candidatos a responsable")
    public List<Map<String, Object>> candidates(@PathVariable UUID id) {
        return useCases.responsibleCandidates(id);
    }

    @PutMapping("/callouts/{id}/responsible")
    @Operation(summary = "Asignar responsable de una convocatoria")
    public void responsible(@PathVariable UUID id, @RequestBody Responsible r) {
        useCases.responsible(id, r);
    }

    @PostMapping("/callouts/{id}/responsible/change")
    @Operation(summary = "Cambiar o retirar al responsable con auditoría")
    public void changeResponsible(@PathVariable UUID id, @RequestBody ResponsibleChange r) {
        useCases.changeResponsible(id, r);
    }

    @GetMapping("/callouts/{id}/responsible/history")
    @Operation(summary = "Consultar historial de responsables")
    public List<Map<String, Object>> history(@PathVariable UUID id) {
        return useCases.responsibleHistory(id);
    }

    @GetMapping("/schedule")
    @Operation(summary = "Consultar programación diaria")
    public List<CalloutResponse> schedule(@RequestParam LocalDate date) {
        return useCases.schedule(date).stream().map(CalloutResponse::from).toList();
    }

    @GetMapping("/schedule/pdf")
    @Operation(summary = "Descargar programación diaria en PDF")
    public ResponseEntity<byte[]> pdf(@RequestParam LocalDate date) throws java.io.IOException {
        return PdfDocument.download(useCases.schedulePdf(date));
    }

    @GetMapping("/profile/photos")
    @Operation(summary = "Consultar convocatorias con fotos visibles en mi perfil")
    public List<Map<String, Object>> photos() {
        return useCases.myPhotos();
    }
}
