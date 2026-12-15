package pe.cruzroja.convocatorias.operations.infrastructure;

import org.springframework.stereotype.Component;
import pe.cruzroja.convocatorias.operations.application.GraduationSettings;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery;
import pe.cruzroja.convocatorias.shared.application.HourTargetsQuery.Condition;

@Component
public class ContractGraduationSettings implements GraduationSettings {
    private final HourTargetsQuery targets;

    public ContractGraduationSettings(HourTargetsQuery targets) {
        this.targets = targets;
    }

    @Override
    public Double requiredHours(boolean graduated) {
        // La conversión al contrato numérico histórico pertenece al contexto consumidor.
        var hours = targets.requiredHours(graduated ? Condition.GRADUADO : Condition.FORMACION);
        return hours == null ? null : hours.doubleValue();
    }
}
