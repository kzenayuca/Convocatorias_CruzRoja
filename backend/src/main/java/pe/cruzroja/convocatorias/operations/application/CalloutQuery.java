package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.domain.Rules.valid;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;

/**
 * Página solicitada del listado de convocatorias. La visibilidad se decide aquí, en la capa de
 * aplicación, y el adaptador SQL solo la traduce para filtrar antes de paginar.
 */
public record CalloutQuery(
        boolean history,
        LocalDateTime now,
        Viewer viewer,
        String search,
        Set<CalloutStatus> statuses,
        int page,
        int size) {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final int MAX_SEARCH = 100;

    public CalloutQuery {
        valid(now != null && viewer != null, "Consulta de convocatorias incompleta.");
        valid(page >= 0, "La página debe ser 0 o mayor.");
        valid(
                size >= 1 && size <= MAX_SIZE,
                "El tamaño de página debe estar entre 1 y " + MAX_SIZE + ".");
        search = search == null || search.isBlank() ? null : search.trim().toLowerCase(Locale.ROOT);
        valid(
                search == null || search.length() <= MAX_SEARCH,
                "La búsqueda admite hasta " + MAX_SEARCH + " caracteres.");
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
    }

    public long offset() {
        return (long) page * size;
    }

    /**
     * Quién consulta y qué reglas de {@link CalloutWorkflow} le aplican.
     *
     * @param chief jefatura ve y gestiona todas las convocatorias.
     * @param responsibleCandidate voluntario graduado que puede gestionar las convocatorias donde
     *     es responsable confirmado.
     */
    public record Viewer(UUID id, boolean chief, boolean responsibleCandidate) {
        public Viewer {
            valid(id != null, "Indica quién consulta.");
        }
    }
}
