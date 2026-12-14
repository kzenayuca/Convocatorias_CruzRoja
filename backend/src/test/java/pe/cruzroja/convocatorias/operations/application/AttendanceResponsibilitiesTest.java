package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.RecordComponent;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.shared.application.GraduationEligibility;

/** Cada caso de uso de asistencia depende solo de los colaboradores de su responsabilidad. */
class AttendanceResponsibilitiesTest {
    private static Set<Class<?>> dependencies(Class<?> useCase) {
        var types = new HashSet<Class<?>>();
        for (var parameter : useCase.getConstructors()[0].getParameterTypes()) {
            types.add(parameter);
            if (parameter.isRecord())
                for (RecordComponent component : parameter.getRecordComponents())
                    types.add(component.getType());
        }
        return types;
    }

    @Test
    void marcacionYRevisionNoDependenDeJustificacionesNiDeReportes() {
        var types = dependencies(AttendanceUseCases.class);
        assertTrue(types.contains(AttendanceRecordRepository.class));
        assertTrue(types.contains(AttendanceReviewRepository.class));
        for (var unrelated :
                List.of(
                        JustificationRepository.class,
                        MonthlyReportRepository.class,
                        ServiceMaintenance.class,
                        ImageInspector.class))
            assertFalse(types.contains(unrelated), unrelated.getSimpleName());
    }

    @Test
    void justificacionesNoDependenDeRevisionesNiDelCierreMensual() {
        var types = dependencies(JustificationUseCases.class);
        assertTrue(types.contains(JustificationRepository.class));
        for (var unrelated :
                List.of(
                        AttendanceReviewRepository.class,
                        MonthlyReportRepository.class,
                        ServiceMaintenance.class))
            assertFalse(types.contains(unrelated), unrelated.getSimpleName());
    }

    @Test
    void reportesSoloConsultanSaldosYNoEjecutanElMantenimiento() {
        var types = dependencies(AttendanceReportUseCases.class);
        assertTrue(types.contains(AttendanceBalances.class));
        for (var unrelated :
                List.of(
                        AttendanceRecordRepository.class,
                        JustificationRepository.class,
                        ServiceMaintenance.class))
            assertFalse(types.contains(unrelated), unrelated.getSimpleName());
    }

    @Test
    void soloElSeguimientoDeGraduacionImplementaElContratoEntreContextos() {
        assertTrue(GraduationEligibility.class.isAssignableFrom(GraduationTracking.class));
        for (var useCase :
                List.of(
                        AttendanceUseCases.class,
                        JustificationUseCases.class,
                        AttendanceReportUseCases.class,
                        MonthlyClosureUseCases.class))
            assertFalse(
                    GraduationEligibility.class.isAssignableFrom(useCase), useCase.getSimpleName());
    }
}
