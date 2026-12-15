package pe.cruzroja.convocatorias.administration.infrastructure;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery;

/** Administración conserva la propiedad de la consulta y de su modelo persistente. */
@Repository
@Transactional(readOnly = true)
public class JpaHourTargetsQuery implements HourTargetsQuery {
    private final EntityManager entities;

    public JpaHourTargetsQuery(EntityManager entities) {
        this.entities = entities;
    }

    @Override
    public BigDecimal requiredHours(Condition condition) {
        return entities.createQuery(
                        "select t.hours from HourTargetEntity t where t.condition = :condition",
                        BigDecimal.class)
                .setParameter("condition", condition.name())
                .getSingleResult();
    }
}
