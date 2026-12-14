package demo.loans.openapi;

import java.nio.file.Files;
import java.nio.file.Path;

import demo.loans.onlineprocess.OnlineProcessStartController;
import demo.loans.onlineprocess.OnlineProcessStartFacade;
import demo.loans.threaddump.ThreadDumpController;
import demo.loans.web.RequestIdContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {OnlineProcessStartController.class, ThreadDumpController.class},
        properties = "springdoc.enable-default-api-docs=true")
@ImportAutoConfiguration({
        SpringDocConfiguration.class,
        SpringDocConfigProperties.class,
        SpringDocWebMvcConfiguration.class
})
@Import({OnlineProcessStartFacade.class, RequestIdContext.class, LoansOpenApiCustomizer.class})
class OpenApiGenTest {
    private static final Path OUTPUT = Path.of("target", "openapi", "openapi.json");
    private static final String PATH = "/startAgreementOnlineProcess";
    private static final String BASELINE = "/baseline" + PATH;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void generatesOpenApiWithCompatibleRequestAndResponseSchemas() throws Exception {
        var response = mvc.perform(get("/openapi.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse();
        JsonNode doc = mapper.readTree(response.getContentAsByteArray());

        assertThat(doc.path("openapi").asText()).startsWith("3.");
        assertThat(doc.at("/servers/0/url").asText()).isEqualTo("/");
        assertRequestContract(doc);
        assertResponseContract(doc);

        var empty = postOperation(doc, "/threaddump/validate").at("/responses/200");
        var voidSchema = empty.at("/content/application~1json/schema");
        assertThat(voidSchema.path("$ref").asText()).isEqualTo("#/components/schemas/SuccessResponse");
        var voidEnvelope = resolve(doc, voidSchema);
        assertThat(voidEnvelope.at("/properties/meta/$ref").asText()).isEqualTo("#/components/schemas/Meta");
        assertThat(voidEnvelope.path("properties").has("data")).isFalse();
        assertThat(voidEnvelope.path("required").valueStream().map(JsonNode::asText))
                .containsExactly("meta");
        var preview = postOperation(doc, "/threaddump/preview")
                .at("/responses/200/content/application~1json/schema");
        var stringEnvelope = resolve(doc, preview);
        assertThat(stringEnvelope.at("/properties/data/type").asText()).isEqualTo("string");
        assertThat(stringEnvelope.path("required").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("meta", "data");
        var meta = stringEnvelope.at("/properties/meta");
        assertThat(meta.path("$ref").asText()).isEqualTo("#/components/schemas/Meta");
        assertThat(resolve(doc, meta).at("/properties/requestId/type").asText()).isEqualTo("string");
        assertThat(resolve(doc, meta).path("required").valueStream().map(JsonNode::asText))
                .contains("requestId");

        var responses = postOperation(doc, "/threaddump/execute").path("responses");
        var schema = responses.at("/200/content/application~1json/schema");
        assertThat(schema.path("$ref").asText()).startsWith("#/components/schemas/SuccessResponse");
        var envelope = resolve(doc, schema);
        assertThat(envelope.path("required").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("meta", "data");
        assertThat(envelope.at("/properties/meta")).isEqualTo(meta);
        var data = envelope.at("/properties/data");
        assertThat(data.path("$ref").asText()).isEqualTo("#/components/schemas/ThreadDumpExecuteResponse");
        var dto = resolve(doc, data);
        assertThat(dto.at("/properties/nodes/items/type").asText()).isEqualTo("string");
        assertThat(dto.at("/properties/dumpId/type").asText()).isEqualTo("string");
        assertThat(dto.at("/properties/dumpId/pattern").asText()).isEqualTo("^TD-[0-9a-f]{32}$");
        assertThat(dto.at("/properties/nodeCount/type").asText()).isEqualTo("integer");
        assertThat(dto.at("/properties/nodeCount/format").asText()).isEqualTo("int64");
        assertThat(dto.at("/properties/nodeCount/minimum").asInt()).isEqualTo(1);
        assertThat(dto.path("required").valueStream().map(JsonNode::asText)).contains("dumpId", "nodeCount");
        assertThat(responses.path("400"))
                .isEqualTo(postOperation(doc, BASELINE).at("/responses/400"));

        Files.createDirectories(OUTPUT.getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(OUTPUT.toFile(), doc);
        mvc.perform(get("/openapi/openapi.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().bytes(Files.readAllBytes(OUTPUT)));
    }

    private static void assertRequestContract(JsonNode doc) {
        for (String endpoint : new String[]{"execute", "preview", "validate"}) {
            var request = requestSchema(doc, "/threaddump/" + endpoint);
            assertThat(request.at("/properties/data/$ref").asText())
                    .isEqualTo("#/components/schemas/ThreadDumpExecuteRequest");
            assertThat(request.at("/properties/meta/type").asText()).isEqualTo("string");
            assertThat(resolve(doc, request.at("/properties/data")).at("/properties/nodes/minItems").asInt())
                    .isEqualTo(1);
        }
        assertThat(postOperation(doc, BASELINE).path("operationId").asText()).isEqualTo("baseline");
        assertThat(postOperation(doc, PATH).path("operationId").asText()).isEqualTo("startAgreementOnlineProcess");
        JsonNode baseline = requestSchema(doc, BASELINE);
        JsonNode candidate = requestSchema(doc, PATH);
        assertThat(candidate).isEqualTo(baseline);
        assertThat(candidate.path("required").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("data", "meta");
        var properties = candidate.path("properties");
        assertThat(properties.path("meta").path("type").asText()).isEqualTo("string");
        var dto = resolve(doc, properties.path("data"));
        assertThat(dto.path("required").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("agreementId", "applicant");
        assertThat(resolve(doc, dto.path("properties").path("applicant"))
                .path("required").valueStream().map(JsonNode::asText)).containsExactly("name");
    }

    private static void assertResponseContract(JsonNode doc) {
        JsonNode baseline = postOperation(doc, BASELINE).path("responses");
        JsonNode candidate = postOperation(doc, PATH).path("responses");
        assertThat(candidate).as("documented responses").isEqualTo(baseline);

        JsonNode success = candidate.path("200");
        assertThat(success.isObject()).as("documented 200 response").isTrue();
        assertThat(success.at("/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/SuccessResponse");

        JsonNode error = candidate.path("400").path("content");
        JsonNode mediaType = error.has("application/json") ? error.path("application/json") : error.path("*/*");
        JsonNode properties = resolve(doc, mediaType.path("schema")).path("properties");
        assertThat(properties.path("code").path("type").asText()).isEqualTo("string");
        JsonNode fields = properties.path("fields");
        assertThat(fields.path("type").asText()).isEqualTo("array");
        JsonNode violation = resolve(doc, fields.path("items")).path("properties");
        assertThat(violation.path("field").path("type").asText()).isEqualTo("string");
        assertThat(violation.path("code").path("type").asText()).isEqualTo("string");
    }

    private static JsonNode postOperation(JsonNode doc, String path) {
        JsonNode operation = doc.path("paths").path(path).path("post");
        assertThat(operation.isObject()).as("documented POST %s", path).isTrue();
        return operation;
    }

    private static JsonNode requestSchema(JsonNode doc, String path) {
        JsonNode body = postOperation(doc, path).path("requestBody");
        assertThat(body.path("required").asBoolean()).isTrue();
        return resolve(doc, body.path("content").path("application/json").path("schema"));
    }

    private static JsonNode resolve(JsonNode doc, JsonNode schema) {
        String ref = schema.path("$ref").asText();
        return ref.startsWith("#/") ? doc.at(ref.substring(1)) : schema;
    }
}
