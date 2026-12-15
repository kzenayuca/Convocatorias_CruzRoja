package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import pe.cruzroja.convocatorias.operations.infrastructure.ContractGraduationSettings;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery.Condition;

class ContractGraduationSettingsTest {
    @Test
    void adapterMapsEachConditionToItsConfiguredHours() {
        var targets = mock(HourTargetsQuery.class);
        when(targets.requiredHours(Condition.FORMACION)).thenReturn(new BigDecimal("150.25"));
        when(targets.requiredHours(Condition.GRADUADO)).thenReturn(new BigDecimal("210.75"));
        var settings = new ContractGraduationSettings(targets);

        assertEquals(150.25, settings.requiredHours(false));
        assertEquals(210.75, settings.requiredHours(true));
        verify(targets).requiredHours(Condition.FORMACION);
        verify(targets).requiredHours(Condition.GRADUADO);
        verifyNoMoreInteractions(targets);
    }

    @Test
    void nullableHoursRemainNullable() {
        var targets = mock(HourTargetsQuery.class);
        assertNull(new ContractGraduationSettings(targets).requiredHours(false));
    }

    @Test
    void missingConfigurationIsNotReplacedWithDefaultHours() {
        var targets = mock(HourTargetsQuery.class);
        var failure = new EmptyResultDataAccessException(1);
        when(targets.requiredHours(Condition.FORMACION)).thenThrow(failure);
        var settings = new ContractGraduationSettings(targets);

        assertSame(
                failure,
                assertThrows(
                        EmptyResultDataAccessException.class, () -> settings.requiredHours(false)));
    }
}
