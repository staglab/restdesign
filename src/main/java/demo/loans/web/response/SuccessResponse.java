package demo.loans.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public final class SuccessResponse<T> extends LoansResponse {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    public final T data;

    public SuccessResponse(String requestId, T data) {
        super(requestId);
        this.data = data;
    }
}
