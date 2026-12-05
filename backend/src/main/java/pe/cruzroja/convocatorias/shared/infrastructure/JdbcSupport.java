package pe.cruzroja.convocatorias.shared.infrastructure;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import pe.cruzroja.convocatorias.shared.application.NotFound;

public abstract class JdbcSupport {
    protected final JdbcTemplate db;

    protected JdbcSupport(JdbcTemplate db) {
        this.db = db;
    }

    /** Scalar queries used as primitives must never silently turn SQL NULL into a value. */
    protected <T> T requiredScalar(String sql, Class<T> type, Object... args) {
        return Objects.requireNonNull(
                db.queryForObject(sql, type, args), "La consulta escalar devolvió SQL NULL.");
    }

    protected Map<String, Object> row(String sql, Object... args) {
        var rows = rows(sql, args);
        if (rows.isEmpty()) throw new NotFound();
        return rows.get(0);
    }

    protected List<Map<String, Object>> rows(String sql, Object... args) {
        return db.queryForList(sql, args).stream().map(this::normalize).toList();
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        var result = new LinkedHashMap<String, Object>();
        row.forEach((key, value) -> result.put(key, normalizeValue(value)));
        return result;
    }

    private Object normalizeValue(Object value) {
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toLocalDateTime();
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        return value;
    }
}
