package pe.cruzroja.convocatorias.operations.domain;

import static pe.cruzroja.convocatorias.shared.domain.Rules.required;

public enum CalloutAction {
    ABRIR,
    CERRAR;

    public static CalloutAction parse(String value) {
        required(value, 30, "Acción");
        try {
            return valueOf(value);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Acción no permitida.", error);
        }
    }
}
