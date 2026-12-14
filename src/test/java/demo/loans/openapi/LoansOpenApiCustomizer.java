package demo.loans.openapi;

import java.util.LinkedHashMap;
import java.util.Map;

import demo.loans.web.V3Api;
import demo.loans.web.request.LoansRequest;
import demo.loans.web.response.LoansResponse;
import demo.loans.web.response.SuccessResponse;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;

class LoansOpenApiCustomizer implements OperationCustomizer, OpenApiCustomizer {
    private final Map<String, Schema> schemas = new LinkedHashMap<>();

    @Override
    public Operation customize(Operation operation, HandlerMethod handler) {
        if (AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), V3Api.class)) {
            customizeRequest(operation, handler);
            customizeResponse(operation, handler);
        }
        return operation;
    }

    private void customizeRequest(Operation operation, HandlerMethod handler) {
        var body = operation.getRequestBody();
        if (body == null || body.getContent() == null) {
            return;
        }
        for (var parameter : handler.getMethodParameters()) {
            if (parameter.hasParameterAnnotation(RequestBody.class)) {
                var data = ResolvableType.forMethodParameter(parameter);
                var schema = envelope(LoansRequest.class, data);
                body.getContent().values().forEach(media -> media.setSchema(schema));
                return;
            }
        }
    }

    private void customizeResponse(Operation operation, HandlerMethod handler) {
        var returnType = handler.getMethod().getReturnType();
        var success = operation.getResponses().get("200");
        if (success == null || LoansResponse.class.isAssignableFrom(returnType)) {
            return;
        }
        if (returnType == void.class) {
            // Only meta is serialized when the method returns void.
            var schema = resolve(new AnnotatedType(LoansResponse.class).name(SuccessResponse.class.getSimpleName()));
            success.setContent(new Content().addMediaType("application/json", new MediaType().schema(schema)));
            return;
        }
        var content = success.getContent();
        if (content != null && content.containsKey("application/json")) {
            var data = ResolvableType.forMethodReturnType(handler.getMethod(), handler.getBeanType());
            content.get("application/json").setSchema(envelope(SuccessResponse.class, data));
        }
    }

    private Schema<?> envelope(Class<?> wrapper, ResolvableType data) {
        var type = ResolvableType.forClassWithGenerics(wrapper, data);
        return resolve(new AnnotatedType(type.getType()));
    }

    private Schema<?> resolve(AnnotatedType type) {
        var resolved = ModelConverters.getInstance(true).resolveAsResolvedSchema(type.resolveAsRef(true));
        schemas.putAll(resolved.referencedSchemas);
        return resolved.schema;
    }

    @Override
    public void customise(OpenAPI api) {
        schemas.forEach(api.getComponents().getSchemas()::putIfAbsent);
    }
}
