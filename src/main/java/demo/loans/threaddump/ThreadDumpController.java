package demo.loans.threaddump;

import java.util.List;
import java.util.UUID;

import demo.loans.web.RequestIdContext;
import demo.loans.web.request.LoansRequest;
import demo.loans.web.V3Api;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@V3Api
public class ThreadDumpController {
    private final RequestIdContext requestId;

    public ThreadDumpController(RequestIdContext requestId) {
        this.requestId = requestId;
    }

    @PostMapping(value = "/threaddump/execute", produces = "application/json")
    @Valid
    public ThreadDumpExecuteResponse execute(@Valid @RequestBody LoansRequest<ThreadDumpExecuteRequest> request) {
        requestId.set(request.meta);
        var nodes = request.data.nodes();
        String dumpId = "TD-" + UUID.randomUUID().toString().replace("-", "");
        return new ThreadDumpExecuteResponse(nodes, dumpId, (long) nodes.size());
    }

    @PostMapping(value = "/threaddump/preview", produces = "application/json")
    public String preview(@Valid @RequestBody LoansRequest<ThreadDumpExecuteRequest> request) {
        requestId.set(request.meta);
        return String.join(", ", request.data.nodes());
    }

    @PostMapping(value = "/threaddump/validate", produces = "application/json")
    public void validate(@Valid @RequestBody LoansRequest<ThreadDumpExecuteRequest> request) {
        requestId.set(request.meta);
    }

    public record ThreadDumpExecuteRequest(@NotEmpty List<String> nodes) {}
    public record ThreadDumpExecuteResponse(
            List<String> nodes,
            @NotNull @Pattern(regexp = "^TD-[0-9a-f]{32}$") String dumpId,
            @NotNull @Min(1) Long nodeCount) {}
}
