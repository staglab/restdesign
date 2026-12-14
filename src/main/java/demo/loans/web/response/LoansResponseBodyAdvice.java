package demo.loans.web.response;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import demo.loans.web.RequestIdContext;
import demo.loans.web.V3Api;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice(annotations = V3Api.class)
class LoansResponseBodyAdvice implements ResponseBodyAdvice<Object> {
    private final RequestIdContext requestId;
    private final ObjectMapper mapper;

    LoansResponseBodyAdvice(RequestIdContext requestId, ObjectMapper mapper) {
        this.mapper = mapper;
        this.requestId = requestId;
    }

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return (MappingJackson2HttpMessageConverter.class.isAssignableFrom(converter)
                || StringHttpMessageConverter.class.isAssignableFrom(converter))
                && !LoansResponse.class.isAssignableFrom(method.getParameterType());
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request,
            ServerHttpResponse response) {
        if ((body == null && method.getParameterType() != void.class)
                || !MediaType.APPLICATION_JSON.isCompatibleWith(mediaType)) {
            return body;
        }
        var envelope = new SuccessResponse<>(requestId.get(), body);
        // MVC selects the converter before invoking advice. The string converter expects JSON text.
        if (StringHttpMessageConverter.class.isAssignableFrom(converter)) {
            try {
                return mapper.writeValueAsString(envelope);
            } catch (JsonProcessingException ex) {
                throw new HttpMessageNotWritableException("Cannot serialize response envelope", ex);
            }
        }
        return envelope;
    }
}
