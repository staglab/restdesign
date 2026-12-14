package demo.loans.web.request;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

import demo.loans.web.V3Api;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

class LoansJacksonConverter extends MappingJackson2HttpMessageConverter {
    LoansJacksonConverter(MappingJackson2HttpMessageConverter original) {
        super(original.getObjectMapper());
        setSupportedMediaTypes(original.getSupportedMediaTypes());
    }

    @Override
    public boolean canRead(Type type, Class<?> contextClass, MediaType mediaType) {
        return contextClass != null && AnnotatedElementUtils.hasAnnotation(contextClass, V3Api.class)
                && super.canRead(type, contextClass, mediaType);
    }

    @Override
    public boolean canWrite(Class<?> type, MediaType mediaType) {
        return false;
    }

    @Override
    public boolean canWrite(Type type, Class<?> contextClass, MediaType mediaType) {
        return false;
    }

    @Override
    public Object read(Type type, Class<?> contextClass, HttpInputMessage input) throws IOException {
        if (input instanceof EnvelopeInput) {
            var types = getObjectMapper().getTypeFactory();
            type = types.constructParametricType(LoansRequest.class, types.constructType(type));
        }
        return super.read(type, contextClass, input);
    }

    record EnvelopeInput(HttpInputMessage delegate) implements HttpInputMessage {
        @Override
        public InputStream getBody() throws IOException {
            return delegate.getBody();
        }

        @Override
        public HttpHeaders getHeaders() {
            return delegate.getHeaders();
        }
    }
}
