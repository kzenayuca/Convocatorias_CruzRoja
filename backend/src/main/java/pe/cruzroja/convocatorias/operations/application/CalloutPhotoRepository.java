package pe.cruzroja.convocatorias.operations.application;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CalloutPhotoRepository {
    void photo(UUID id, byte[] bytes, String type, UUID actor, LocalDateTime at);

    CalloutRepository.TeamPhoto photo(UUID id);

    List<Map<String, Object>> photos(UUID volunteer);
}
