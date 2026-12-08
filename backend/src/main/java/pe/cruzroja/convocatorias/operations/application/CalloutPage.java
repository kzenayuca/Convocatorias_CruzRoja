package pe.cruzroja.convocatorias.operations.application;

import java.util.List;
import java.util.Map;

/** Resultado paginado del listado; {@code items} conserva el contrato JSON de cada convocatoria. */
public record CalloutPage(
        List<Map<String, Object>> items, int page, int size, long totalItems, int totalPages) {
    public CalloutPage {
        items = List.copyOf(items);
    }

    public static CalloutPage of(
            List<Map<String, Object>> items, int page, int size, long totalItems) {
        int totalPages = (int) ((totalItems + size - 1) / size);
        return new CalloutPage(items, page, size, totalItems, totalPages);
    }

    public CalloutPage withItems(List<Map<String, Object>> presented) {
        return new CalloutPage(presented, page, size, totalItems, totalPages);
    }
}
