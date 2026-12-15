package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.membership.infrastructure.JdbcVolunteerRepository;
import pe.cruzroja.convocatorias.membership.infrastructure.JpaVolunteerRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JdbcAttendanceRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JdbcCalloutRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JdbcEnrollmentRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JpaAttendanceRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JpaCalloutRepository;
import pe.cruzroja.convocatorias.operations.infrastructure.JpaEnrollmentRepository;

/** DA-06: los adaptadores JPA colaboran con el adaptador JDBC heredado, no lo extienden. */
class PersistenceAdaptersCompositionTest {
    private static final Map<Class<?>, Class<?>> ADAPTERS =
            Map.of(
                    JpaCalloutRepository.class, JdbcCalloutRepository.class,
                    JpaEnrollmentRepository.class, JdbcEnrollmentRepository.class,
                    JpaAttendanceRepository.class, JdbcAttendanceRepository.class,
                    JpaVolunteerRepository.class, JdbcVolunteerRepository.class);

    @Test
    void jpaAdaptersDoNotInheritFromJdbcAdapters() {
        ADAPTERS.keySet()
                .forEach(
                        jpa ->
                                assertEquals(
                                        Object.class,
                                        jpa.getSuperclass(),
                                        jpa.getSimpleName() + " no debe extender un adaptador"));
    }

    @Test
    void jpaAdaptersKeepEveryContractThatTheLegacyAdapterImplements() {
        ADAPTERS.forEach(
                (jpa, jdbc) -> {
                    for (Class<?> contract : jdbc.getInterfaces()) {
                        assertTrue(
                                contract.isAssignableFrom(jpa),
                                jpa.getSimpleName() + " debe seguir implementando " + contract);
                    }
                });
    }
}
