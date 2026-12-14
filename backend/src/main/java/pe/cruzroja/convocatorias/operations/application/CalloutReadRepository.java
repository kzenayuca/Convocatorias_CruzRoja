package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Lecturas de convocatorias, sin comandos de gestión ni reservas de códigos. */
public interface CalloutReadRepository {
    CalloutView snapshot(UUID id, boolean lock);

    CalloutView view(UUID id);

    List<CalloutView> views();

    List<CalloutView> schedule(LocalDate day, UUID volunteer);

    boolean attended(UUID callout, UUID volunteer);

    String responsiblePhone(UUID callout, UUID volunteer);
}
