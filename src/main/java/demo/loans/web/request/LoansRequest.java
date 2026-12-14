package demo.loans.web.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class LoansRequest<T> {
    @NotNull
    @Valid
    public T data;

    @NotBlank
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    public String meta;
}
