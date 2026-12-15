package pe.cruzroja.convocatorias.shared.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.jackson.TypeNameResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.PathVariable;

/** Documentación en la frontera HTTP, sin acoplar el núcleo a Swagger. */
@Configuration
public class OpenApiConfiguration {
    @Bean
    ModelResolver apiModelResolver(ObjectMapper objectMapper) {
        // La documentación debe respetar los mixins snake_case de las respuestas reales.
        return new ModelResolver(objectMapper, new SchemaNames());
    }

    /**
     * Nombres completos y únicos, pero válidos en OpenAPI: el '$' de las clases anidadas no cumple
     * ^[a-zA-Z0-9.\-_]+$ y los importadores estrictos (ZAP) rechazan el contrato.
     */
    static final class SchemaNames extends TypeNameResolver {
        SchemaNames() {
            setUseFqn(true);
        }

        @Override
        protected String getNameOfClass(Class<?> type) {
            return super.getNameOfClass(type).replace('$', '.');
        }
    }

    private static final String BEARER = "BearerAuth";
    private static final Map<String, String> FEATURES =
            Map.ofEntries(
                    Map.entry("AuthController", "Membresía · Autenticación"),
                    Map.entry("AccountsController", "Membresía · Cuentas y perfil"),
                    Map.entry("AnnualEnrollmentController", "Membresía · Ciclo anual"),
                    Map.entry(
                            "AdministrationController",
                            "Administración · Configuración institucional"),
                    Map.entry("NoticesController", "Comunicaciones · Notificaciones y comunicados"),
                    Map.entry("ServicesController", "Operaciones · Convocatorias"),
                    Map.entry("EnrollmentController", "Operaciones · Inscripción y asignación"),
                    Map.entry("AttendanceController", "Operaciones · Asistencia, horas y reportes"),
                    Map.entry(
                            "JustificationsController",
                            "Operaciones · Justificaciones y reemplazos"),
                    Map.entry("MaterialsController", "Operaciones · Materiales"),
                    Map.entry("QueryController", "Sistema · Salud"));

    @Bean
    OpenAPI convocatoriasOpenApi() {
        var error =
                new ObjectSchema()
                        .addProperty(
                                "mensaje", new StringSchema().description("Descripción del error."))
                        .required(List.of("mensaje"));
        return new OpenAPI()
                .info(
                        new Info()
                                .title("Convocatorias · Cruz Roja Filial Arequipa")
                                .version("2.7.0")
                                .description(
                                        "Monolito modular. Autenticación Bearer JWT sin sesiones. "
                                                + "Obtenga accessToken con POST /api/v1/auth/login y úselo en Authorize. "
                                                + "El logout no revoca copias emitidas: vencen al expirar. "
                                                + "Los horarios operativos se interpretan en America/Lima. "
                                                + "Los objetos de respuesta dinámicos se describen como mapas; "
                                                + "no se inventan propiedades que el controlador no declara."))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BEARER,
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("JWT")
                                                .description(
                                                        "Solo el JWT, sin escribir el prefijo Bearer."))
                                .addSchemas("ApiError", error))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    GlobalOperationCustomizer moduleContracts() {
        return (operation, handler) -> {
            var controller = handler.getBeanType().getSimpleName();
            var method = handler.getMethod();
            operation.setTags(List.of(FEATURES.getOrDefault(controller, "Sistema")));
            if (operation.getSummary() == null) operation.setSummary(method.getName());
            boolean health = controller.equals("QueryController");
            boolean login = controller.equals("AuthController") && method.getName().equals("login");
            boolean register =
                    controller.equals("AccountsController") && method.getName().equals("register");
            if (health || login || register) operation.setSecurity(List.of());
            if (!health) {
                operation
                        .getResponses()
                        .addApiResponse("400", error("Datos o formato no válidos."));
                if (!register)
                    operation
                            .getResponses()
                            .addApiResponse(
                                    "401",
                                    error(
                                            login
                                                    ? "Credenciales incorrectas o cuenta no activa."
                                                    : "Bearer ausente, inválido, expirado o cuenta inactiva."));
                if (!login && !register)
                    operation
                            .getResponses()
                            .addApiResponse(
                                    "403", error("Cuenta sin permisos para esta operación."));
                if (Arrays.stream(handler.getMethodParameters())
                        .anyMatch(p -> p.hasParameterAnnotation(PathVariable.class))) {
                    operation
                            .getResponses()
                            .addApiResponse(
                                    "404",
                                    error("Recurso no encontrado o no visible para la cuenta."));
                }
            }
            if (method.getReturnType() == void.class
                    && operation.getResponses().get("200") != null) {
                operation
                        .getResponses()
                        .get("200")
                        .setDescription("Operación completada; cuerpo vacío.");
                operation.getResponses().get("200").setContent(null);
            }
            if (method.getGenericReturnType().getTypeName().contains("byte[]")) {
                var content = new Content();
                if (method.getName().toLowerCase(java.util.Locale.ROOT).contains("pdf")) {
                    content.addMediaType("application/pdf", binary());
                } else {
                    content.addMediaType("image/png", binary())
                            .addMediaType("image/jpeg", binary());
                }
                operation
                        .getResponses()
                        .addApiResponse(
                                "200",
                                new ApiResponse()
                                        .description(
                                                "Archivo privado; requiere Bearer y permisos del recurso.")
                                        .content(content));
            }
            if (controller.equals("AdministrationController")
                    && method.getName().equals("update")) {
                var target =
                        new Schema<BigDecimal>()
                                .type("number")
                                .minimum(new BigDecimal("0.01"))
                                .maximum(new BigDecimal("100000"))
                                .multipleOf(new BigDecimal("0.01"));
                var targets =
                        new ObjectSchema()
                                .addProperty("trainingHours", target)
                                .addProperty("graduateHours", target)
                                .required(List.of("trainingHours", "graduateHours"))
                                .description(
                                        "Metas mayores a cero; el JSON debe expresar cada valor con máximo dos decimales.");
                operation
                        .getRequestBody()
                        .setContent(
                                new Content()
                                        .addMediaType(
                                                "application/json",
                                                new MediaType().schema(targets)));
            }
            return operation;
        };
    }

    private static MediaType binary() {
        return new MediaType().schema(new StringSchema().format("binary"));
    }

    private static ApiResponse error(String description) {
        return new ApiResponse()
                .description(description)
                .content(
                        new Content()
                                .addMediaType(
                                        "application/json",
                                        new MediaType()
                                                .schema(
                                                        new Schema<>()
                                                                .$ref(
                                                                        "#/components/schemas/ApiError"))));
    }

    @Bean
    GroupedOpenApi membershipApi() {
        return module("membresia", "membership");
    }

    @Bean
    GroupedOpenApi operationsApi() {
        return module("operaciones", "operations");
    }

    @Bean
    GroupedOpenApi communicationsApi() {
        return module("comunicaciones", "communications");
    }

    @Bean
    GroupedOpenApi administrationApi() {
        return module("administracion", "administration");
    }

    private static GroupedOpenApi module(String group, String module) {
        return GroupedOpenApi.builder()
                .group(group)
                .packagesToScan("pe.cruzroja.convocatorias." + module)
                .pathsToMatch("/api/v1/**")
                .build();
    }
}
