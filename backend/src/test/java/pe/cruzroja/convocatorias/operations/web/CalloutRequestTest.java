package pe.cruzroja.convocatorias.operations.web;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.operations.domain.ServiceWindow;
import pe.cruzroja.convocatorias.operations.domain.TeamCapacity;

class CalloutRequestTest {
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void flatJsonContractMapsIntoTypedWindowAndCapacity() throws Exception {
        var request =
                json.readValue(
                        """
                        {
                          "title": "Guardia",
                          "description": "Apoyo comunitario",
                          "start": "2030-01-05T08:00:00",
                          "end": "2030-01-05T11:00:00",
                          "deadline": "2030-01-04T08:00:00",
                          "location": "Arequipa",
                          "requirements": "Curso afín",
                          "totalVolunteers": 4,
                          "radioSlots": 1,
                          "pilotSlots": 0,
                          "graduateSlots": 2,
                          "kind": "SERVICIO",
                          "area": "Salud",
                          "code": "T-001",
                          "serviceType": "Guardia"
                        }
                        """,
                        ServicesController.CalloutRequest.class);

        var command = request.toCommand();
        assertEquals(
                new ServiceWindow(
                        LocalDateTime.of(2030, 1, 5, 8, 0),
                        LocalDateTime.of(2030, 1, 5, 11, 0),
                        LocalDateTime.of(2030, 1, 4, 8, 0)),
                command.window());
        assertEquals(new TeamCapacity(4, 2, 1, 0), command.capacity());
        assertEquals("I", command.category());

        var serialized = json.readTree(json.writeValueAsBytes(request));
        assertTrue(serialized.has("start"));
        assertTrue(serialized.has("totalVolunteers"));
        assertFalse(serialized.has("window"));
        assertFalse(serialized.has("capacity"));
    }

    @Test
    void missingTotalCapacityRemainsAClientError() throws Exception {
        var request =
                json.readValue(
                        """
                        {
                          "title": "Guardia",
                          "description": "Apoyo comunitario",
                          "start": "2030-01-05T08:00:00",
                          "end": "2030-01-05T11:00:00",
                          "deadline": "2030-01-04T08:00:00",
                          "location": "Arequipa",
                          "requirements": "Curso afín",
                          "kind": "SERVICIO",
                          "area": "Salud",
                          "serviceType": "Guardia"
                        }
                        """,
                        ServicesController.CalloutRequest.class);

        assertThrows(IllegalArgumentException.class, request::toCommand);
    }
}
