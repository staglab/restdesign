package demo.loans.web.request;

import java.lang.reflect.Type;

import demo.loans.web.RequestIdContext;
import demo.loans.web.V3Api;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.SmartValidator;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

@ControllerAdvice(annotations = V3Api.class)
class LoansRequestBodyAdvice extends RequestBodyAdviceAdapter {
    private final SmartValidator validator;
    private final RequestIdContext requestId;

    LoansRequestBodyAdvice(SmartValidator validator, RequestIdContext requestId) {
        this.validator = validator;
        this.requestId = requestId;
    }

    @Override
    public boolean supports(MethodParameter parameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return LoansJacksonConverter.class.isAssignableFrom(converterType);
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage input, MethodParameter parameter,
                                           Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) {
        return new LoansJacksonConverter.EnvelopeInput(input);
    }

    @Override
    public Object afterBodyRead(Object body, HttpInputMessage input, MethodParameter parameter,
                                Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        if (body == null) {
            return null;
        }
        LoansRequest<?> request = (LoansRequest<?>) body;
        var errors = new BeanPropertyBindingResult(request, "loansRequest");
        // A group sequence alone still traverses @Valid associations for the meta group.
        validator.validateValue(LoansRequest.class, "meta", request.meta, errors, LoansRequest.MetaChecks.class);
        if (!errors.hasErrors()) {
            validator.validate(request, errors);
        }
        if (errors.hasErrors()) {
            throw new EnvelopeValidationException(parameter, errors);
        }

        requestId.set(request.meta);
        return request.data;
    }

    // Spring's afterBodyRead contract has no checked exceptions.
    static final class EnvelopeValidationException extends RuntimeException {
        EnvelopeValidationException(MethodParameter parameter, BeanPropertyBindingResult errors) {
            super(new MethodArgumentNotValidException(parameter, errors));
        }
    }
}
