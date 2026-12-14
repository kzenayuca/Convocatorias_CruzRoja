package pe.cruzroja.convocatorias.operations.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import pe.cruzroja.convocatorias.operations.application.CalloutView;

final class CalloutViewMapper implements RowMapper<CalloutView> {
    @Override
    public CalloutView mapRow(ResultSet r, int row) throws SQLException {
        return new CalloutView(
                r.getObject("id", UUID.class),
                r.getString("title"),
                r.getString("description"),
                r.getObject("start_at", LocalDateTime.class),
                r.getObject("end_at", LocalDateTime.class),
                r.getObject("deadline", LocalDateTime.class),
                r.getString("location"),
                r.getString("requirements"),
                r.getString("status"),
                r.getString("kind"),
                r.getString("area"),
                r.getString("contact"),
                r.getObject("responsible_id", UUID.class),
                r.getObject("created_by", UUID.class),
                r.getObject("opened_at", LocalDateTime.class),
                r.getObject("closed_at", LocalDateTime.class),
                r.getString("observations"),
                r.getString("service_code"),
                r.getString("service_type"),
                r.getString("service_category"),
                r.getObject("code_year", Integer.class),
                r.getObject("code_sequence", Integer.class),
                r.getObject("code_created_at", LocalDateTime.class),
                r.getObject("total_volunteers", Integer.class),
                r.getInt("socorrista_slots"),
                r.getInt("graduate_slots"),
                r.getInt("trainee_slots"),
                r.getInt("radio_slots"),
                r.getInt("pilot_slots"),
                r.getBigDecimal("planned_hours"),
                r.getBoolean("has_photo"),
                r.getObject("photo_uploaded_at", LocalDateTime.class),
                r.getString("responsible_name"));
    }
}
