package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.web.ServicesController;
import pe.cruzroja.convocatorias.shared.web.WebSerializationConfiguration;

class CalloutContractTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000010");

    @Test
    void listAndDetailPreserveFlatJsonAndExplicitNulls() throws Exception {
        var fields = fields();
        fields.put("description", null);
        fields.put("location", null);
        fields.put("requirements", null);
        fields.put("deadline", null);
        verifyEndpoints(fields, null);
    }

    @Test
    void listAndDetailPreserveOptionalCodePhotoAndOwnEnrollment() throws Exception {
        var fields = fields();
        fields.put("responsible_id", ID);
        fields.put("responsible_name", "Ana");
        fields.put("opened_at", fields.get("start_at"));
        fields.put("closed_at", fields.get("end_at"));
        fields.put("observations", "Servicio terminado");
        fields.put("service_code", "I-ENE-2030-001");
        fields.put("service_category", "I");
        fields.put("code_year", 2030);
        fields.put("code_sequence", 1);
        fields.put("code_created_at", fields.get("start_at"));
        fields.put("has_photo", true);
        fields.put("photo_uploaded_at", fields.get("end_at"));
        verifyEndpoints(fields, new CalloutDetails.OwnEnrollment(ID, "CONFIRMADA", "SOCORRISTA"));
    }

    private void verifyEndpoints(Map<String, Object> fields, CalloutDetails.OwnEnrollment own)
            throws Exception {
        var builder = new Jackson2ObjectMapperBuilder();
        new WebSerializationConfiguration().limaDateTimes().customize(builder);
        var mapper = builder.build();
        var positions = List.of(new CalloutWorkflow.PositionCount("TOTAL", 2, 1));
        var details =
                new CalloutDetails(
                        CalloutFixture.from(fields),
                        2,
                        positions,
                        false,
                        false,
                        false,
                        false,
                        List.of("SOCORRISTA"),
                        own,
                        "Consultar a jefatura",
                        "PENDIENTE",
                        "PROGRAMADO");
        var cases = mock(ServicesUseCases.class);
        when(cases.callouts(any(ServicesUseCases.CalloutSearch.class)))
                .thenReturn(CalloutPage.of(List.of(details), 0, 20, 1));
        when(cases.detail(ID)).thenReturn(details);
        var mvc =
                MockMvcBuilders.standaloneSetup(new ServicesController(cases))
                        .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                        .build();
        var expected = new LinkedHashMap<>(fields);
        expected.put("contact", details.contact());
        expected.put("positions", positions);
        expected.put("can_edit", false);
        expected.put("can_operate", false);
        expected.put("can_view_team", false);
        expected.put("can_upload_photo", false);
        expected.put("eligible_positions", List.of("SOCORRISTA"));
        expected.put("my_enrollment", own);
        expected.put("coverage", "PENDIENTE");
        expected.put("execution", "PROGRAMADO");
        var expectedJson = mapper.readTree(mapper.writeValueAsString(expected));
        var list =
                mvc.perform(get("/api/v1/callouts"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        var detail =
                mvc.perform(get("/api/v1/callouts/" + ID))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertEquals(expectedJson, mapper.readTree(list).get("items").get(0));
        assertEquals(expectedJson, mapper.readTree(detail));
    }

    private Map<String, Object> fields() {
        var fields = new LinkedHashMap<String, Object>();
        for (var key :
                List.of(
                        "responsible_id",
                        "responsible_name",
                        "opened_at",
                        "closed_at",
                        "observations",
                        "service_code",
                        "service_category",
                        "code_year",
                        "code_sequence",
                        "code_created_at",
                        "photo_uploaded_at")) fields.put(key, null);
        fields.put("id", ID);
        fields.put("title", "Guardia");
        fields.put("description", "Apoyo de salud");
        fields.put("start_at", LocalDateTime.of(2030, 1, 5, 8, 0));
        fields.put("end_at", LocalDateTime.of(2030, 1, 5, 11, 0));
        fields.put("deadline", LocalDateTime.of(2030, 1, 4, 8, 0));
        fields.put("location", "Arequipa");
        fields.put("requirements", "Primeros auxilios");
        fields.put("status", "ABIERTA");
        fields.put("kind", "SERVICIO");
        fields.put("area", "Voluntariado");
        fields.put("contact", "");
        fields.put("created_by", ID);
        fields.put("service_type", "Apoyo");
        fields.put("total_volunteers", 2);
        fields.put("socorrista_slots", 2);
        fields.put("graduate_slots", 0);
        fields.put("trainee_slots", 0);
        fields.put("radio_slots", 0);
        fields.put("pilot_slots", 0);
        fields.put("planned_hours", new BigDecimal("3"));
        fields.put("has_photo", false);
        return fields;
    }
}
