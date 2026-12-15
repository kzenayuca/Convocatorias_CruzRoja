package pe.cruzroja.convocatorias.shared.application;

import java.math.BigDecimal;

/**
 * Consulta pública de Administración. No expone entidades ni permite modificar metas. Una condición
 * sin configuración produce un error de acceso a datos; no una meta por defecto.
 */
public interface HourTargetsQuery {
    enum Condition {
        FORMACION,
        GRADUADO
    }

    BigDecimal requiredHours(Condition condition);
}
