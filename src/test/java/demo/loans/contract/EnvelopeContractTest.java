package demo.loans.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import demo.loans.onlineprocess.OnlineProcessStartFacade;
import demo.loans.onlineprocess.StartOnlineProcessBodyDto;
import demo.loans.web.RequestIdContext;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

    @Test
    void wrapsSuccessfulDtoAndLeavesValidationErrorsAlone() throws Exception {
        mvc.perform(post("/threaddump/execute").contentType("application/json").content("""
                {"meta":"r-1","data":{"nodes":["node-1"]}}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.requestId").value("r-1"))
                .andExpect(jsonPath("$.data.nodes[0]").value("node-1"))
                .andExpect(jsonPath("$.data.dumpId").value(org.hamcrest.Matchers.matchesPattern("^TD-[0-9a-f]{32}$")))
                .andExpect(jsonPath("$.data.nodeCount").value(1));

        mvc.perform(post("/threaddump/execute").contentType("application/json").content("""
                {"meta":"r-2","data":{"nodes":[]}}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields[0].field").value("data.nodes"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void wrapsStringAsJsonOnce() throws Exception {
        mvc.perform(post("/threaddump/preview").contentType("application/json").content("""
                {"meta":"r-3","data":{"nodes":["узел-1","node-2"]}}
                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.meta.requestId").value("r-3"))
                .andExpect(jsonPath("$.data").value("узел-1, node-2"));
    }

    @Test
    void wrapsVoidResponseWithoutData() throws Exception {
        mvc.perform(post("/threaddump/validate").contentType("application/json").content("""
                {"meta":"r-4","data":{"nodes":["node-1"]}}
                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().json("""
                        {"meta":{"requestId":"r-4"}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @BeforeEach
    void clearRecordedCalls() {
        facade.calls.clear();
    }

    @Test
    void swaggerUiUsesTheGeneratedFileAndRuntimeGenerationIsDisabled() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/openapi.json/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/openapi/openapi.json"));
        mvc.perform(get("/openapi.json")).andExpect(status().isNotFound());
    }

    @Test
    void bothEndpointsDeliverTheSamePayloadAndTheirOwnRequestId() throws Exception {
        mvc.perform(post(BASELINE).contentType("application/json").content(envelope(PAYLOAD, "\"r-1\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.requestId").value("r-1"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());
        mvc.perform(post(PATH).contentType("application/json").content(envelope(PAYLOAD, "\"r-2\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.requestId").value("r-2"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());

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
                Arguments.of(PAYLOAD, validation(field("meta", "NotBlank"))),
                Arguments.of("{\"meta\":\"r-1\"}", validation(field("data", "NotNull"))),
                Arguments.of(envelope("null", "\"r-1\""), validation(field("data", "NotNull"))),
                Arguments.of("{\"data\":" + PAYLOAD + "}", validation(field("meta", "NotBlank"))),
                Arguments.of(envelope(PAYLOAD, "null"), validation(field("meta", "NotBlank"))),
                Arguments.of(envelope(PAYLOAD, "\" \""), validation(field("meta", "NotBlank"))),
                Arguments.of(envelope("{\"agreementId\":\"a-42\"}", "\"r-1\""),
                        validation(field("data.applicant", "NotNull"))),
                Arguments.of(envelope(nestedInvalid, "\"\""), validation(field("meta", "NotBlank"))),
                Arguments.of(envelope(nestedInvalid, "\"r-1\""),
                        validation(field("data.agreementId", "NotBlank"), field("data.applicant.name", "NotBlank"))));
    }

    private JsonNode errorResponse(String path, String body) throws Exception {
        var response = mvc.perform(post(path).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString());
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
