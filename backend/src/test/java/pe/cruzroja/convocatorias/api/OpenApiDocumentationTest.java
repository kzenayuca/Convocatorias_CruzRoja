package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import pe.cruzroja.convocatorias.administration.application.AdministrationUseCases;
import pe.cruzroja.convocatorias.administration.web.AdministrationController;
import pe.cruzroja.convocatorias.communications.application.NoticesUseCases;
import pe.cruzroja.convocatorias.communications.web.NoticesController;
import pe.cruzroja.convocatorias.membership.application.AccountsUseCases;
import pe.cruzroja.convocatorias.membership.application.AnnualEnrollmentUseCases;
import pe.cruzroja.convocatorias.membership.infrastructure.security.*;
import pe.cruzroja.convocatorias.membership.web.AccountsController;
import pe.cruzroja.convocatorias.membership.web.AnnualEnrollmentController;
import pe.cruzroja.convocatorias.operations.application.*;
import pe.cruzroja.convocatorias.operations.web.*;
import pe.cruzroja.convocatorias.shared.application.ExecutionContext;
import pe.cruzroja.convocatorias.shared.web.*;

/** Arranca MVC, documentación y seguridad reales; los casos de uso no acceden a PostgreSQL. */
@SpringBootTest(
        classes = OpenApiDocumentationTest.DocumentationApplication.class,
        properties = {
            "springdoc.use-fqn=true",
            "springdoc.paths-to-match=/api/v1/**",
            "springdoc.override-with-generic-response=false",
            "springdoc.swagger-ui.disable-swagger-default-url=true",
            "springdoc.swagger-ui.persist-authorization=false",
            "springdoc.api-docs.version=OPENAPI_3_0"
        })
@AutoConfigureMockMvc
class OpenApiDocumentationTest {
    @Configuration
    @org.springframework.context.annotation.ComponentScan(
            basePackages = "pe.cruzroja.convocatorias.membership.web",
            useDefaultFilters = false,
            includeFilters =
                    @org.springframework.context.annotation.ComponentScan.Filter(
                            type = org.springframework.context.annotation.FilterType.REGEX,
                            pattern = ".*MembershipSerializationConfiguration"))
    @EnableAutoConfiguration(
            exclude = {
                DataSourceAutoConfiguration.class,
                HibernateJpaAutoConfiguration.class,
                FlywayAutoConfiguration.class
            })
    @Import({
        OpenApiConfiguration.class,
        SecurityConfig.class,
        JwtConfiguration.class,
        AccessTokens.class,
        SecurityErrorHandler.class,
        ApiErrorHandler.class,
        AuthController.class,
        AccountsController.class,
        AnnualEnrollmentController.class,
        AdministrationController.class,
        NoticesController.class,
        ServicesController.class,
        EnrollmentController.class,
        AttendanceController.class,
        JustificationsController.class,
        MaterialsController.class,
        QueryController.class,
        WebSerializationConfiguration.class
    })
    static class DocumentationApplication {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired RequestMappingHandlerMapping mappings;
    @MockBean AuthenticationManager manager;
    @MockBean JdbcUserDetailsService users;
    @MockBean AccountsUseCases accounts;
    @MockBean AnnualEnrollmentUseCases annual;
    @MockBean ExecutionContext context;
    @MockBean AdministrationUseCases administration;
    @MockBean NoticesUseCases notices;
    @MockBean ServicesUseCases services;
    @MockBean EnrollmentUseCases enrollments;
    @MockBean AttendanceUseCases attendance;
    @MockBean JustificationUseCases justifications;
    @MockBean AttendanceReportUseCases reports;
    @MockBean MonthlyClosureUseCases closure;
    @MockBean GraduationTracking graduation;
    @MockBean ReplacementUseCases replacements;
    @MockBean MaterialsUseCases materials;

    JsonNode specification(String suffix) throws Exception {
        var response =
                mvc.perform(get("/v3/api-docs" + suffix)).andExpect(status().isOk()).andReturn();
        return json.readTree(response.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void allControllerMappingsAppearInTheContractWithUniqueOperationIds() throws Exception {
        var spec = specification("");
        assertEquals("3.0.1", spec.get("openapi").asText());
        assertEquals(
                "Convocatorias · Cruz Roja Filial Arequipa",
                spec.path("info").path("title").asText());
        var paths = spec.get("paths");
        assertNotNull(paths);
        mappings.getHandlerMethods()
                .forEach(
                        (mapping, handler) -> {
                            for (var path : mapping.getPatternValues()) {
                                if (!path.startsWith("/api/v1/")) continue;
                                for (var method : mapping.getMethodsCondition().getMethods()) {
                                    assertTrue(
                                            paths.path(path)
                                                    .has(
                                                            method.name()
                                                                    .toLowerCase(
                                                                            java.util.Locale.ROOT)),
                                            method + " " + path + " falta en OpenAPI");
                                }
                            }
                        });
        var ids = new HashSet<String>();
        paths.forEach(
                item ->
                        item.forEach(
                                operation -> {
                                    assertTrue(
                                            ids.add(operation.path("operationId").asText()),
                                            "operationId duplicado");
                                    assertFalse(operation.path("tags").isEmpty());
                                }));
        assertTrue(
                ids.size() > 70, "Deben documentarse todos los controladores, no solo el listado.");
    }

    @Test
    void bearerSecurityExemptsOnlyPublicOperations() throws Exception {
        var spec = specification("");
        assertEquals("bearer", spec.at("/components/securitySchemes/BearerAuth/scheme").asText());
        assertEquals(
                "JWT", spec.at("/components/securitySchemes/BearerAuth/bearerFormat").asText());
        assertTrue(spec.at("/security/0/BearerAuth").isArray());
        for (var path : Set.of("/api/v1/health", "/api/v1/auth/login", "/api/v1/auth/register")) {
            var method = path.endsWith("health") ? "get" : "post";
            var security = spec.path("paths").path(path).path(method).path("security");
            assertTrue(security.isArray() && security.isEmpty(), path);
        }
        var protectedOperation = spec.path("paths").path("/api/v1/administration").path("get");
        assertTrue(protectedOperation.path("responses").has("401"));
        assertTrue(protectedOperation.path("responses").has("403"));
        assertFalse(spec.path("paths").has("/api/v1/auth/csrf"));
        mvc.perform(get("/api/v1/administration")).andExpect(status().isUnauthorized());
    }

    @Test
    void eachGroupContainsOnlyItsOwnControllers() throws Exception {
        for (var entry :
                java.util.Map.of(
                                "membresia", "/api/v1/auth/login",
                                "administracion", "/api/v1/administration",
                                "comunicaciones", "/api/v1/notifications",
                                "operaciones", "/api/v1/callouts")
                        .entrySet()) {
            var spec = specification("/" + entry.getKey());
            assertTrue(spec.path("paths").has(entry.getValue()), entry.getKey());
            assertTrue(spec.path("components").path("securitySchemes").has("BearerAuth"));
            assertFalse(spec.path("paths").has("/api/v1/health"));
            if (!entry.getKey().equals("administracion"))
                assertFalse(spec.path("paths").has("/api/v1/administration"));
        }
    }

    @Test
    void voidBinaryMultipartAndValidationContractsMatchTheControllers() throws Exception {
        var spec = specification("");
        var paths = spec.path("paths");
        assertFalse(
                paths.path("/api/v1/administration")
                        .path("put")
                        .path("responses")
                        .path("200")
                        .has("content"));
        assertTrue(
                paths.path("/api/v1/reports/pdf")
                        .path("get")
                        .path("responses")
                        .path("200")
                        .path("content")
                        .has("application/pdf"));
        assertTrue(
                paths.path("/api/v1/callouts/{id}/photo")
                        .path("get")
                        .path("responses")
                        .path("200")
                        .path("content")
                        .has("image/png"));
        var request =
                paths.path("/api/v1/enrollments/{id}/cancel-request")
                        .path("post")
                        .path("requestBody")
                        .path("content");
        assertTrue(request.has("application/json"));
        assertTrue(request.has("multipart/form-data"));
        var targets =
                paths.path("/api/v1/administration")
                        .path("put")
                        .path("requestBody")
                        .path("content")
                        .path("application/json")
                        .path("schema");
        assertEquals(
                100000, targets.path("properties").path("trainingHours").path("maximum").asInt());
        assertEquals(2, targets.path("required").size());
    }

    @Test
    void swaggerLoadsWithoutAuthenticatingAndDoesNotPersistTokens() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        var response =
                mvc.perform(get("/v3/api-docs/swagger-config"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertFalse(
                json.readTree(response.getResponse().getContentAsString())
                        .path("persistAuthorization")
                        .asBoolean());
    }

    @Test
    void exportGeneratedJsonAndYamlWithoutStartingABusinessDatabase() throws Exception {
        var output = Path.of("target", "openapi");
        Files.createDirectories(output);
        var spec = specification("");
        Files.writeString(
                output.resolve("convocatorias.openapi.json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(spec));
        var yaml =
                mvc.perform(get("/v3/api-docs.yaml"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        assertTrue(yaml.contains("openapi: 3.0.1"));
        Files.writeString(output.resolve("convocatorias.openapi.yaml"), yaml);
    }

    @Test
    void similarlyNamedModelsDoNotOverwriteOtherModulesAndJsonNamesMatch() throws Exception {
        var spec = specification("");
        var schemas = spec.path("components").path("schemas");
        var annualRequestSchema =
                spec.path("paths")
                        .path("/api/v1/profile/annual-enrollments")
                        .path("post")
                        .path("requestBody")
                        .path("content")
                        .path("application/json")
                        .path("schema");
        var annualModel = spec.at(annualRequestSchema.path("$ref").asText().substring(1));
        assertTrue(annualModel.path("properties").has("year"));
        var replacement =
                spec.path("paths")
                        .path("/api/v1/enrollments/{id}/cancel-request")
                        .path("post")
                        .path("requestBody")
                        .path("content")
                        .path("application/json")
                        .path("schema");
        var replacementModel = spec.at(replacement.path("$ref").asText().substring(1));
        assertTrue(replacementModel.path("properties").has("reason"));
        assertFalse(replacementModel.path("properties").has("year"));
        assertNotEquals(
                annualRequestSchema.path("$ref").asText(), replacement.path("$ref").asText());
        var profile =
                schemas.findValues("properties").stream()
                        .filter(node -> node.has("occupation") && node.has("graduated"))
                        .findFirst()
                        .orElseThrow();
        assertTrue(profile.has("radio_qualified"));
        assertFalse(profile.has("radioQualified"));
    }

    @Test
    void schemaNamesAreValidForStrictOpenApiImporters() throws Exception {
        // ZAP rejects the whole contract when a component name contains '$'.
        var spec = specification("");
        var names = spec.path("components").path("schemas").fieldNames();
        assertTrue(names.hasNext());
        names.forEachRemaining(name -> assertTrue(name.matches("^[a-zA-Z0-9.\\-_]+$"), name));
        var references = spec.findValues("$ref");
        assertFalse(references.isEmpty());
        for (var reference : references) {
            assertFalse(
                    spec.at(reference.asText().substring(1)).isMissingNode(), reference.asText());
        }
    }
}
