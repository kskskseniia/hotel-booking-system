package com.kseniia.hotelbooking.hotel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = HotelServiceApplication.class,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "jwt.secret=hotel-security-test-secret-at-least-32-bytes"
        }
)
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void documentsHotelServiceApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/hotels'].get").exists())
                .andExpect(jsonPath("$.paths['/api/hotels'].post").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/statistics'].get").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/statistics'].get.parameters[?(@.name == 'name')]").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/statistics'].get.parameters[?(@.name == 'address')]").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/statistics'].get.parameters[?(@.name == 'sort')]").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].delete").exists())
                .andExpect(jsonPath("$.paths['/api/rooms'].get").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/statistics'].get").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/statistics'].get.parameters[?(@.name == 'hotelId')]").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/statistics'].get.parameters[?(@.name == 'available')]").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/statistics'].get.parameters[?(@.name == 'sort')]").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/recommend'].get").exists())
                .andExpect(jsonPath("$.paths['/api/rooms'].post").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].delete").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/{id}/confirm-availability'].post").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/{id}/release'].post").exists())
                .andExpect(jsonPath("$.paths['/api/rooms'].post.responses['400'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms'].post.responses['401'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms'].post.responses['403'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms'].post.responses['500'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].put.requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/UpdateHotelRequest"))
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].put.responses['404'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/hotels/{id}'].delete.responses['409'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].put.requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/UpdateRoomRequest"))
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].put.responses['400'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].put.responses['404'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/rooms/{id}'].delete.responses['409'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.required").isArray())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.timestamp").exists())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.status").exists())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.error").exists())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.message").exists())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.path").exists());
    }

    @Test
    void documentsEveryOperationWithSummaryAndDescription() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertEveryOperationIsDocumented(objectMapper.readTree(openApi).path("paths"));
    }

    @Test
    void documentsPaginatedHotelAndRoomContracts() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode document = objectMapper.readTree(openApi);
        assertPagedContract(document, "/api/hotels", "HotelPageResponse", "HotelResponse");
        assertPagedContract(document, "/api/rooms", "RoomPageResponse", "RoomResponse");
    }

    private void assertEveryOperationIsDocumented(JsonNode paths) {
        Iterator<Map.Entry<String, JsonNode>> pathEntries = paths.fields();
        while (pathEntries.hasNext()) {
            Map.Entry<String, JsonNode> path = pathEntries.next();
            Iterator<Map.Entry<String, JsonNode>> operations = path.getValue().fields();
            while (operations.hasNext()) {
                Map.Entry<String, JsonNode> operation = operations.next();
                if (HTTP_METHODS.contains(operation.getKey())) {
                    assertThat(operation.getValue().path("summary").asText())
                            .as("%s %s summary", operation.getKey(), path.getKey())
                            .isNotBlank();
                    assertThat(operation.getValue().path("description").asText())
                            .as("%s %s description", operation.getKey(), path.getKey())
                            .isNotBlank();
                }
            }
        }
    }

    private void assertPagedContract(
            JsonNode document,
            String path,
            String responseSchema,
            String itemSchema
    ) {
        JsonNode operation = document.path("paths").path(path).path("get");
        JsonNode page = parameter(operation, "page");
        JsonNode size = parameter(operation, "size");

        assertThat(page.path("in").asText()).isEqualTo("query");
        assertThat(page.path("required").asBoolean()).isFalse();
        assertThat(page.path("schema").path("default").asText()).isEqualTo("0");
        assertThat(page.path("schema").path("minimum").asText()).isEqualTo("0");

        assertThat(size.path("in").asText()).isEqualTo("query");
        assertThat(size.path("required").asBoolean()).isFalse();
        assertThat(size.path("schema").path("default").asInt()).isEqualTo(20);
        assertThat(size.path("schema").path("minimum").asInt()).isEqualTo(1);
        assertThat(size.path("schema").path("maximum").asInt()).isEqualTo(100);

        assertThat(operation.path("responses").path("200").path("content")
                .path("application/json").path("schema").path("$ref").asText())
                .isEqualTo("#/components/schemas/" + responseSchema);
        JsonNode response = document.path("components").path("schemas").path(responseSchema);
        assertThat(response.path("properties").path("content").path("type").asText()).isEqualTo("array");
        assertThat(response.path("properties").path("content").path("items").path("$ref").asText())
                .isEqualTo("#/components/schemas/" + itemSchema);
        assertThat(response.path("properties").has("page")).isTrue();
        assertThat(response.path("properties").has("size")).isTrue();
        assertThat(response.path("properties").has("totalElements")).isTrue();
        assertThat(response.path("properties").has("totalPages")).isTrue();
        assertThat(response.path("properties").has("first")).isTrue();
        assertThat(response.path("properties").has("last")).isTrue();
    }

    private JsonNode parameter(JsonNode operation, String name) {
        for (JsonNode parameter : operation.path("parameters")) {
            if (name.equals(parameter.path("name").asText())) {
                return parameter;
            }
        }
        throw new AssertionError("OpenAPI parameter not found: " + name);
    }
}
