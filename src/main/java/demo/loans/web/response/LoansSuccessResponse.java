package demo.loans.web.response;

import jakarta.validation.constraints.NotNull;

public record LoansSuccessResponse<T>(@NotNull String meta, @NotNull T data) {}
