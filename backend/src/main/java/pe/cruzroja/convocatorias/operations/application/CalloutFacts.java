package pe.cruzroja.convocatorias.operations.application;

import java.util.List;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.Participant;

/**
 * Lecturas que necesitan las reglas de una convocatoria. Separarlas del puerto completo permite
 * evaluarlas con datos cargados por lote sin cambiar las reglas.
 */
public interface CalloutFacts {
    List<Callout.Member> members(UUID callout);

    Participant participant(UUID volunteer);

    boolean annualEligible(UUID volunteer, int year);
}
