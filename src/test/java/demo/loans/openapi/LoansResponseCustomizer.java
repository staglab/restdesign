package demo.loans.openapi;

import java.util.LinkedHashMap;
import java.util.Map;

import demo.loans.web.response.LoansSuccessResponse;
import demo.loans.web.response.WrapLoansResponse;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

class LoansResponseCustomizer implements OperationCustomizer, OpenApiCustomizer {
    private final Map<String, Schema> schemas = new LinkedHashMap<>();

    @Override
    public Operation customize(Operation operation, HandlerMethod handler) {
        if (!AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), WrapLoansResponse.class)
                || handler.getMethod().getReturnType() == LoansSuccessResponse.class) {
            return operation;
        }
        var success = operation.getResponses().get("200");
        if (success == null || success.getContent() == null) {
            return operation;
        }
        var json = success.getContent().get("application/json");
        if (json == null) {
            return operation;
        }

        var data = ResolvableType.forMethodReturnType(handler.getMethod(), handler.getBeanType());
        var envelope = ResolvableType.forClassWithGenerics(LoansSuccessResponse.class, data);
        // Match the generator's OpenAPI 3.1 dialect.
        var resolved = ModelConverters.getInstance(true).resolveAsResolvedSchema(
                new AnnotatedType(envelope.getType()).resolveAsRef(true));
        schemas.putAll(resolved.referencedSchemas);
        json.setSchema(resolved.schema);
        return operation;
    }

    @Override
    public void customise(OpenAPI api) {
        schemas.forEach(api.getComponents().getSchemas()::putIfAbsent);
    }
}
