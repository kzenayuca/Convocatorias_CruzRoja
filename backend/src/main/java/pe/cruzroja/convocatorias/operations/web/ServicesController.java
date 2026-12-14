package pe.cruzroja.convocatorias.operations.web;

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
import pe.cruzroja.convocatorias.operations.application.ServicesUseCases.Operation;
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
    public CalloutPage<CalloutResponse> callouts(
            @RequestParam(defaultValue = "false") boolean history,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + CalloutQuery.DEFAULT_SIZE) int size,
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
    public CalloutResponse detail(@PathVariable UUID id) {
        return CalloutResponse.from(useCases.detail(id));
    }

    @PostMapping("/callouts")
    public Map<String, UUID> create(@RequestBody CalloutRequest r) {
        return useCases.create(r.toCommand());
    }

    @PutMapping("/callouts/{id}")
    public void edit(@PathVariable UUID id, @RequestBody CalloutRequest r) {
        useCases.edit(id, r.toCommand());
    }

    @PostMapping("/callouts/{id}/status")
    public void status(@PathVariable UUID id, @RequestBody StatusRequest r) {
        useCases.status(id, new Status(CalloutStatus.parse(r.status())));
    }

    @GetMapping("/enrollments")
    public List<Map<String, Object>> mine() {
        return useCases.mine();
    }

    @GetMapping("/callouts/{id}/enrollments")
    public List<Map<String, Object>> applicants(@PathVariable UUID id) {
        return useCases.applicants(id);
    }

    @PostMapping("/enrollments/{id}/review")
    public void review(@PathVariable UUID id, @RequestBody Review r) {
        useCases.review(id, r);
    }

    @PostMapping("/callouts/{id}/operation")
    public void operation(@PathVariable UUID id, @RequestBody OperationRequest r) {
        useCases.operation(id, new Operation(CalloutAction.parse(r.action()), r.observations()));
    }

    @PostMapping("/callouts/{id}/photo")
    public void photo(@PathVariable UUID id, @RequestParam MultipartFile file)
            throws java.io.IOException {
        if (file.getSize() > 10L * 1024 * 1024)
            throw new org.springframework.web.multipart.MaxUploadSizeExceededException(
                    10L * 1024 * 1024);
        useCases.photo(id, file.getBytes());
    }

    @GetMapping("/callouts/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        var p = useCases.photo(id);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .contentType(MediaType.parseMediaType(p.type()))
                .body(p.bytes());
    }

    @GetMapping("/service-codes")
    public List<Map<String, Object>> codes() {
        return useCases.codes();
    }

    @GetMapping("/callouts/{id}/responsible-candidates")
    public List<Map<String, Object>> candidates(@PathVariable UUID id) {
        return useCases.responsibleCandidates(id);
    }

    @PutMapping("/callouts/{id}/responsible")
    public void responsible(@PathVariable UUID id, @RequestBody Responsible r) {
        useCases.responsible(id, r);
    }

    @PostMapping("/callouts/{id}/responsible/change")
    public void changeResponsible(@PathVariable UUID id, @RequestBody ResponsibleChange r) {
        useCases.changeResponsible(id, r);
    }

    @GetMapping("/callouts/{id}/responsible/history")
    public List<Map<String, Object>> history(@PathVariable UUID id) {
        return useCases.responsibleHistory(id);
    }

    @GetMapping("/schedule")
    public List<CalloutResponse> schedule(@RequestParam LocalDate date) {
        return useCases.schedule(date).stream().map(CalloutResponse::from).toList();
    }

    @GetMapping("/schedule/pdf")
    public ResponseEntity<byte[]> pdf(@RequestParam LocalDate date) throws java.io.IOException {
        return PdfDocument.download(useCases.schedulePdf(date));
    }

    @GetMapping("/profile/photos")
    public List<Map<String, Object>> photos() {
        return useCases.myPhotos();
    }
}
