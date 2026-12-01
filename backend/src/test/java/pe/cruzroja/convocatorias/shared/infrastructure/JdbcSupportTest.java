package pe.cruzroja.convocatorias.shared.infrastructure;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcSupportTest {
    private final JdbcTemplate database = mock(JdbcTemplate.class);
    private final ScalarQueries queries = new ScalarQueries(database);

    @Test
    void preservesFalseAndZeroRatherThanTreatingThemAsMissing() {
        when(database.queryForObject("boolean", Boolean.class, "id")).thenReturn(false);
        when(database.queryForObject("integer", Integer.class, "id")).thenReturn(0);
        assertFalse(queries.requiredScalar("boolean", Boolean.class, "id"));
        assertEquals(0, queries.requiredScalar("integer", Integer.class, "id"));
    }

    @Test
    void rejectsSqlNullExplicitlyInsteadOfImplicitUnboxingOrInventingAnAnswer() {
        when(database.queryForObject("boolean", Boolean.class, "id")).thenReturn(null);
        var error =
                assertThrows(
                        NullPointerException.class,
                        () -> queries.requiredScalar("boolean", Boolean.class, "id"));
        assertEquals("La consulta escalar devolvió SQL NULL.", error.getMessage());
    }

    @Test
    void doesNotHideMissingRowsOrDatabaseErrors() {
        var missing = new EmptyResultDataAccessException(1);
        when(database.queryForObject("integer", Integer.class, "id")).thenThrow(missing);
        assertSame(
                missing,
                assertThrows(
                        EmptyResultDataAccessException.class,
                        () -> queries.requiredScalar("integer", Integer.class, "id")));
    }

    private static final class ScalarQueries extends JdbcSupport {
        private ScalarQueries(JdbcTemplate database) {
            super(database);
        }
    }
}
