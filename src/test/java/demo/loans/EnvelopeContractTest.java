package demo.loans;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EnvelopeContractTest {
    private static final String PATH = "/startAgreementOnlineProcess";
    private static final String BASELINE = "/baseline" + PATH;
    private static final String PAYLOAD = """
            {"agreementId":"a-42","applicant":{"name":"Ann"}}
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired RecordingFacade facade;

    private record Call(StartOnlineProcessBodyDto data, String requestId) {}

    @BeforeEach
    void clearRecordedCalls() {
        facade.calls.clear();
    }

    @Test
    void bothEndpointsDeliverTheSamePayloadAndTheirOwnRequestId() throws Exception {
        mvc.perform(post(BASELINE).contentType("application/json").content(envelope(PAYLOAD, "\"r-1\"")))
                .andExpect(status().isOk());
        mvc.perform(post(PATH).contentType("application/json").content(envelope(PAYLOAD, "\"r-2\"")))
                .andExpect(status().isOk());

        var data = new StartOnlineProcessBodyDto("a-42", new StartOnlineProcessBodyDto.Applicant("Ann"));
        assertThat(facade.calls).containsExactly(new Call(data, "r-1"), new Call(data, "r-2"));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void badRequestsKeepTheSameStatusAndErrorBody(String body, String expected) throws Exception {
        JsonNode baseline = errorResponse(BASELINE, body);
        JsonNode candidate = errorResponse(PATH, body);
        assertThat(candidate).isEqualTo(baseline).isEqualTo(mapper.readTree(expected));
        assertThat(facade.calls).isEmpty();
    }

    static Stream<Arguments> invalidRequests() {
        String nestedInvalid = """
                {"agreementId":"","applicant":{"name":""}}
                """;
        return Stream.of(
                Arguments.of("", unreadable()),
                Arguments.of("null", unreadable()),
                Arguments.of("{", unreadable()),
                Arguments.of("[]", unreadable()),
                Arguments.of(envelope("[]", "\"r-1\""), unreadable()),
                Arguments.of(envelope(PAYLOAD, "{}"), unreadable()),
                Arguments.of(PAYLOAD, validation(field("data", "NotNull"), field("meta", "NotBlank"))),
                Arguments.of("{\"meta\":\"r-1\"}", validation(field("data", "NotNull"))),
                Arguments.of(envelope("null", "\"r-1\""), validation(field("data", "NotNull"))),
                Arguments.of("{\"data\":" + PAYLOAD + "}", validation(field("meta", "NotBlank"))),
                Arguments.of(envelope(PAYLOAD, "null"), validation(field("meta", "NotBlank"))),
                Arguments.of(envelope(PAYLOAD, "\" \""), validation(field("meta", "NotBlank"))),
                Arguments.of(envelope("{\"agreementId\":\"a-42\"}", "\"r-1\""),
                        validation(field("data.applicant", "NotNull"))),
                Arguments.of(envelope(nestedInvalid, "\"\""),
                        validation(field("data.agreementId", "NotBlank"), field("data.applicant.name", "NotBlank"),
                                field("meta", "NotBlank"))));
    }

    @Test
    void publishedSchemasDescribeTheSameEnvelopeAndNestedDto() throws Exception {
        var response = mvc.perform(get("/openapi.json")).andExpect(status().isOk()).andReturn();
        JsonNode doc = mapper.readTree(response.getResponse().getContentAsString());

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

    private JsonNode errorResponse(String path, String body) throws Exception {
        var response = mvc.perform(post(path).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString());
    }

    private static JsonNode requestSchema(JsonNode doc, String path) {
        JsonNode body = doc.path("paths").path(path).path("post").path("requestBody");
        assertThat(body.path("required").asBoolean()).isTrue();
        return resolve(doc, body.path("content").path("application/json").path("schema"));
    }

    private static JsonNode resolve(JsonNode doc, JsonNode schema) {
        String ref = schema.path("$ref").asText();
        return ref.startsWith("#/") ? doc.at(ref.substring(1)) : schema;
    }

    private static String envelope(String data, String meta) {
        return "{\"data\":" + data + ",\"meta\":" + meta + "}";
    }

    private static String unreadable() {
        return """
                {"code":"INVALID_JSON","fields":[]}
                """;
    }

    private static String validation(String... fields) {
        return "{\"code\":\"VALIDATION_FAILED\",\"fields\":[" + String.join(",", fields) + "]}";
    }

    private static String field(String name, String constraint) {
        return """
                {"field":"%s","code":"%s"}
                """.formatted(name, constraint);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FacadeConfiguration {
        @Bean
        @Primary
        RecordingFacade recordingFacade(RequestIdContext requestId) {
            return new RecordingFacade(requestId);
        }
    }

    static class RecordingFacade extends OnlineProcessStartFacade {
        private final RequestIdContext requestId;
        private final List<Call> calls = new ArrayList<>();

        RecordingFacade(RequestIdContext requestId) {
            super(requestId);
            this.requestId = requestId;
        }

        @Override
        public void startAgreementOnlineProcess(StartOnlineProcessBodyDto data) {
            calls.add(new Call(data, requestId.get()));
        }
    }
}
