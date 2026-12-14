package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.application.Projection.id;
import static pe.cruzroja.convocatorias.shared.application.Projection.time;

import java.util.*;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.Participant;

/**
 * Carga por lote los datos que las reglas consultan por convocatoria (equipo, participante y ciclo
 * anual). Sustituye N consultas por resultado por un número fijo de consultas por página.
 */
final class PreloadedCalloutFacts implements CalloutFacts {
    private final CalloutRepository repository;
    private final Map<UUID, List<Callout.Member>> members;
    private final Set<Integer> years;
    private final Map<UUID, Participant> participants = new HashMap<>();
    private final Map<UUID, Map<Integer, Boolean>> eligibility = new HashMap<>();

    private PreloadedCalloutFacts(
            CalloutRepository repository,
            Map<UUID, List<Callout.Member>> members,
            Set<Integer> years) {
        this.repository = repository;
        this.members = members;
        this.years = years;
    }

    static PreloadedCalloutFacts load(
            CalloutRepository repository, List<Map<String, Object>> callouts) {
        var ids = new LinkedHashSet<UUID>();
        var years = new TreeSet<Integer>();
        for (var c : callouts) {
            ids.add(id(c, "id"));
            var start = time(c, "start_at");
            if (start != null) years.add(start.getYear());
        }
        return new PreloadedCalloutFacts(repository, repository.membersByCallout(ids), years);
    }

    @Override
    public List<Callout.Member> members(UUID callout) {
        var team = members.get(callout);
        return team != null ? team : repository.members(callout);
    }

    /** Se carga al primer uso: la jefatura sin perfil voluntario no debe fallar si no se usa. */
    @Override
    public Participant participant(UUID volunteer) {
        return participants.computeIfAbsent(volunteer, repository::participant);
    }

    @Override
    public boolean annualEligible(UUID volunteer, int year) {
        var known =
                eligibility.computeIfAbsent(
                        volunteer, user -> repository.annualEligibility(user, years));
        var eligible = known.get(year);
        return eligible != null ? eligible : repository.annualEligible(volunteer, year);
    }
}
