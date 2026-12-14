package demo.loans.web.response;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public abstract class LoansResponse {
    @Valid
    @NotNull
    public final Meta meta;

    protected LoansResponse(String requestId) {
        this.meta = new Meta(requestId);
    }

    public static final class Meta {
        @NotNull
        public final String requestId;

        public Meta(String requestId) {
            this.requestId = requestId;
        }
    }
}
