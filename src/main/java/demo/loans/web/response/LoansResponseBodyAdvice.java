package demo.loans.web.response;

import demo.loans.web.RequestIdContext;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice(annotations = WrapLoansResponse.class)
class LoansResponseBodyAdvice implements ResponseBodyAdvice<Object> {
    private final RequestIdContext requestId;

    LoansResponseBodyAdvice(RequestIdContext requestId) {
        this.requestId = requestId;
    }

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return MappingJackson2HttpMessageConverter.class.isAssignableFrom(converter)
                && method.getParameterType() != LoansSuccessResponse.class;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request,
            ServerHttpResponse response) {
        return body == null ? null : new LoansSuccessResponse<>(requestId.get(), body);
    }
}
