package demo.loans.onlineprocess;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StartOnlineProcessBodyDto(
        @NotBlank @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String agreementId,
        @NotNull @Valid Applicant applicant) {

    public record Applicant(@NotBlank @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {}
}
