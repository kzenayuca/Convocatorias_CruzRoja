package pe.cruzroja.convocatorias.membership.application;

import java.time.LocalDateTime;
import java.util.*;

public interface AnnualEnrollmentRepository {
    List<AnnualEnrollmentSummary> list(UUID user);

    boolean register(UUID user, int year, UUID actor, LocalDateTime at);

    /**
     * Registra con origen GRADUACION los ciclos de los años indicados que aún no existan. Los años
     * los entrega Operaciones mediante {@code ServiceParticipation#commitmentYears}.
     */
    void preserveCommitments(UUID user, Collection<Integer> years, UUID actor, LocalDateTime at);

    void graduation(
            UUID user, UUID actor, LocalDateTime at, GraduationEligibilityData data, String reason);

    record GraduationEligibilityData(double balance, double target) {}
}
