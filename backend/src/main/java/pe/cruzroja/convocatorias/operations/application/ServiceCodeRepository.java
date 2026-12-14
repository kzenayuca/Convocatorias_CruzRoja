package pe.cruzroja.convocatorias.operations.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.domain.ServiceCode;

public interface ServiceCodeRepository {
    int nextCodeSequence(String category, int year);

    boolean codeReserved(String code);

    void generatedCode(UUID id, ServiceCode code);

    void recordCode(UUID id, String code, String type, UUID actor);

    List<Map<String, Object>> codes();
}
