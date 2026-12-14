package demo.loans.onlineprocess;

import demo.loans.web.RequestIdContext;
import demo.loans.web.request.LoansRequest;
import demo.loans.web.request.UnwrapLoansRequest;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OnlineProcessStartController {
    private final OnlineProcessStartFacade facade;
    private final RequestIdContext requestId;

    public OnlineProcessStartController(OnlineProcessStartFacade facade, RequestIdContext requestId) {
        this.facade = facade;
        this.requestId = requestId;
    }

    @PostMapping(path = "/baseline/startAgreementOnlineProcess", consumes = "application/json")
    public void baseline(@RequestBody @Valid LoansRequest<StartOnlineProcessBodyDto> request) {
        requestId.set(request.meta);
        facade.startAgreementOnlineProcess(request.data);
    }

    @UnwrapLoansRequest
    @PostMapping(path = "/startAgreementOnlineProcess", consumes = "application/json")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = StartAgreementRequest.class)))
    public void startAgreementOnlineProcess(@RequestBody @Valid StartOnlineProcessBodyDto data) {
        facade.startAgreementOnlineProcess(data);
    }

    public static class StartAgreementRequest extends LoansRequest<StartOnlineProcessBodyDto> {}
}
