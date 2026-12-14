package demo.loans.onlineprocess;

import demo.loans.web.RequestIdContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class OnlineProcessStartFacade {
    private static final Logger log = LoggerFactory.getLogger(OnlineProcessStartFacade.class);
    private final RequestIdContext requestId;

    public OnlineProcessStartFacade(RequestIdContext requestId) {
        this.requestId = requestId;
    }

    public void startAgreementOnlineProcess(StartOnlineProcessBodyDto data) {
        log.atInfo().addKeyValue("requestId", requestId.get()).log("Agreement process started");
    }
}
