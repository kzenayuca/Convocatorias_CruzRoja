package pe.cruzroja.convocatorias.operations.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.util.Map;

/** Adaptación de fixtures históricos; nunca se usa en el contrato de producción. */
public final class CalloutFixture {
    private static final ObjectMapper MAPPER =
            new ObjectMapper()
                    .findAndRegisterModules()
                    .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    private CalloutFixture() {}

    public static CalloutView from(Map<String, ?> fields) {
        return MAPPER.convertValue(fields, CalloutView.class);
    }
}
