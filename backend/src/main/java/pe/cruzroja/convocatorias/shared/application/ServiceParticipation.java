package pe.cruzroja.convocatorias.shared.application;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * Contrato público para que cambios de cuenta reevalúen compromisos futuros sin acoplar módulos.
 * Operaciones es su propietaria: es la única que conoce convocatorias e inscripciones.
 */
public interface ServiceParticipation {
    void lockCommitments(UUID volunteer);

    void reevaluate(UUID volunteer);

    /**
     * Años de los servicios con inscripción confirmada que empiezan desde {@code from}; Membresía
     * los usa para conservar esos compromisos al registrar una graduación.
     */
    Set<Integer> commitmentYears(UUID volunteer, LocalDateTime from);
}
