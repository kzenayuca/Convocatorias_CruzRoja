package pe.cruzroja.convocatorias.membership.infrastructure;

import java.sql.Array;
import java.sql.SQLException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;
import pe.cruzroja.convocatorias.shared.application.VolunteerEligibility;
import pe.cruzroja.convocatorias.shared.infrastructure.JdbcSupport;

/** Membresía responde la elegibilidad desde sus propias tablas: cuentas, perfiles y ciclos. */
@Repository
public class JdbcVolunteerEligibility extends JdbcSupport implements VolunteerEligibility {
    public JdbcVolunteerEligibility(JdbcTemplate db) {
        super(db);
    }

    @Override
    public Standing standing(UUID volunteer) {
        var p =
                row(
                        "SELECT u.status,u.role,u.graduated,p.radio_qualified,p.pilot_qualified FROM users u JOIN volunteer_profiles p ON p.user_id=u.id WHERE u.id=?",
                        volunteer);
        return new Standing(
                "ACTIVO".equals(p.get("status")),
                "VOLUNTARIO".equals(p.get("role")),
                Boolean.TRUE.equals(p.get("graduated")),
                Boolean.TRUE.equals(p.get("radio_qualified")),
                Boolean.TRUE.equals(p.get("pilot_qualified")));
    }

    @Override
    public Map<Integer, Boolean> annualEligibility(UUID volunteer, Collection<Integer> years) {
        var eligibility = new HashMap<Integer, Boolean>();
        if (years.isEmpty()) return eligibility;
        var args = new ArrayList<Object>(years);
        args.add(volunteer);
        db.query(
                "SELECT y.year,NOT u.graduated OR EXISTS(SELECT 1 FROM annual_enrollments a WHERE a.user_id=u.id AND a.year=y.year) FROM (VALUES "
                        + String.join(
                                ",", Collections.nCopies(years.size(), "(CAST(? AS INTEGER))"))
                        + ") AS y(year) CROSS JOIN users u WHERE u.id=?",
                (RowCallbackHandler) r -> eligibility.put(r.getInt(1), r.getBoolean(2)),
                args.toArray());
        return eligibility;
    }

    @Override
    public Enablement enablement(UUID volunteer) {
        var found = new ArrayList<Enablement>(1);
        db.query(
                "SELECT u.status='ACTIVO' AND u.role='VOLUNTARIO',NOT u.graduated,ARRAY(SELECT a.year FROM annual_enrollments a WHERE a.user_id=u.id) FROM users u JOIN volunteer_profiles p ON p.user_id=u.id WHERE u.id=?",
                (RowCallbackHandler)
                        r ->
                                found.add(
                                        new Enablement(
                                                r.getBoolean(1),
                                                r.getBoolean(2),
                                                years(r.getArray(3)))),
                volunteer);
        return found.isEmpty() ? Enablement.NONE : found.get(0);
    }

    @Override
    public List<UUID> activeAccounts() {
        return db.queryForList(
                "SELECT u.id FROM users u JOIN volunteer_profiles p ON p.user_id=u.id WHERE u.status='ACTIVO' AND u.role='VOLUNTARIO'",
                UUID.class);
    }

    private static Set<Integer> years(Array array) throws SQLException {
        var years = new HashSet<Integer>();
        for (Object year : (Object[]) array.getArray()) years.add(((Number) year).intValue());
        return years;
    }
}
