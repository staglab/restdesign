package demo.loans.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

@Component
@RequestScope
public class RequestIdContext {
    private static final String ATTRIBUTE = RequestIdContext.class.getName();
    private final HttpServletRequest request;

    public RequestIdContext(HttpServletRequest request) {
        this.request = request;
    }

    public void set(String requestId) {
        request.setAttribute(ATTRIBUTE, requestId);
    }

    public String get() {
        return (String) request.getAttribute(ATTRIBUTE);
    }
}
