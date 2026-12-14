package demo.loans.onlineprocess;

import demo.loans.web.V3Api;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@V3Api
public class OnlineProcessStartController {
    private final OnlineProcessStartFacade facade;

    public OnlineProcessStartController(OnlineProcessStartFacade facade) {
        this.facade = facade;
    }

    @PostMapping(path = "/baseline/startAgreementOnlineProcess",
            consumes = "application/json", produces = "application/json")
    public void baseline(@RequestBody @Valid StartOnlineProcessBodyDto data) {
        facade.startAgreementOnlineProcess(data);
    }

    @PostMapping(path = "/startAgreementOnlineProcess",
            consumes = "application/json", produces = "application/json")
    public void startAgreementOnlineProcess(@RequestBody @Valid StartOnlineProcessBodyDto data) {
        facade.startAgreementOnlineProcess(data);
    }
}
