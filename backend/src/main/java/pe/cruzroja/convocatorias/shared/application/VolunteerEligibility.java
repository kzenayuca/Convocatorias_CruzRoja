package pe.cruzroja.convocatorias.shared.application;

import java.util.*;

/**
 * Contrato entre contextos para la elegibilidad de un voluntario. Membresía es su propietaria: es
 * la única que conoce cuentas, perfiles y ciclos anuales y la única que lo implementa. Operaciones
 * lo consume para aplicar sus reglas de convocatoria sin leer esas tablas.
 */
public interface VolunteerEligibility {
    /** Condición de la cuenta; lanza {@link NotFound} si no existe la cuenta con su perfil. */
    Standing standing(UUID volunteer);

    /**
     * Habilitación anual por año en una sola lectura. Un voluntario en formación está habilitado
     * todos los años; uno graduado solo en los años con ciclo anual registrado.
     */
    Map<Integer, Boolean> annualEligibility(UUID volunteer, Collection<Integer> years);

    /** Años habilitados para filtrar listados; {@link Enablement#NONE} si la cuenta no existe. */
    Enablement enablement(UUID volunteer);

    /** Cuentas activas que pueden recibir avisos operativos. */
    List<UUID> activeAccounts();

    record Standing(
            boolean active,
            boolean volunteer,
            boolean graduated,
            boolean radioQualified,
            boolean pilotQualified) {}

    /**
     * Voluntario activo con su habilitación anual: {@code everyYear} para quien está en formación,
     * o los años con ciclo anual registrado para quien está graduado.
     */
    record Enablement(boolean activeVolunteer, boolean everyYear, Set<Integer> years) {
        public static final Enablement NONE = new Enablement(false, false, Set.of());

        public Enablement {
            years = Set.copyOf(years);
        }

        public boolean enabled(int year) {
            return activeVolunteer && (everyYear || years.contains(year));
        }
    }
}
