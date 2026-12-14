package pe.cruzroja.convocatorias.operations.application;

import java.util.List;

/** Resultado paginado del listado; {@code items} conserva el contrato JSON de cada convocatoria. */
public record CalloutPage<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
    public CalloutPage {
        items = List.copyOf(items);
    }

    public static <T> CalloutPage<T> of(List<T> items, int page, int size, long totalItems) {
        int totalPages = (int) ((totalItems + size - 1) / size);
        return new CalloutPage<>(items, page, size, totalItems, totalPages);
    }

    public <U> CalloutPage<U> withItems(List<U> presented) {
        return new CalloutPage<>(presented, page, size, totalItems, totalPages);
    }
}
