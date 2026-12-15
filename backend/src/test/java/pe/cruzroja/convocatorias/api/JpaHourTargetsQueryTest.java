package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.administration.infrastructure.JpaHourTargetsQuery;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery.Condition;

class JpaHourTargetsQueryTest {
    @Test
    @SuppressWarnings("unchecked")
    void readsEachConditionFromAdministrationsOwnModelWithoutLosingPrecision() {
        var entities = mock(EntityManager.class);
        TypedQuery<BigDecimal> query = mock(TypedQuery.class);
        when(entities.createQuery(anyString(), eq(BigDecimal.class))).thenReturn(query);
        when(query.setParameter(eq("condition"), anyString())).thenReturn(query);
        var training = new BigDecimal("150.25");
        var graduate = new BigDecimal("210.75");
        when(query.getSingleResult()).thenReturn(training, graduate);
        var targets = new JpaHourTargetsQuery(entities);

        assertEquals(training, targets.requiredHours(Condition.FORMACION));
        assertEquals(graduate, targets.requiredHours(Condition.GRADUADO));
        verify(entities, times(2))
                .createQuery(
                        "select t.hours from HourTargetEntity t where t.condition = :condition",
                        BigDecimal.class);
        verify(query).setParameter("condition", "FORMACION");
        verify(query).setParameter("condition", "GRADUADO");
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingRowRetainsJpaFailureForSpringExceptionTranslation() {
        var entities = mock(EntityManager.class);
        TypedQuery<BigDecimal> query = mock(TypedQuery.class);
        when(entities.createQuery(anyString(), eq(BigDecimal.class))).thenReturn(query);
        when(query.setParameter("condition", "FORMACION")).thenReturn(query);
        when(query.getSingleResult()).thenThrow(new NoResultException());

        assertThrows(
                NoResultException.class,
                () -> new JpaHourTargetsQuery(entities).requiredHours(Condition.FORMACION));
    }
}
