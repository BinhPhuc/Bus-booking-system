package com.example.busbooking.dto.operator.request;

import com.example.busbooking.enums.OperatorStatus;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateOperatorRequest(
        @NotNull @NotBlank String name,
        @NotNull @NotBlank String address,
        @NotNull @NotBlank String phone,
        @NotNull @NotBlank String email) {

    @JsonAnySetter
    public void rejectUnknown(String name, Object value) {
        throw new IllegalArgumentException("Unsupported request field");
    }

    public OperatorRequest toOperatorRequest() {
        return new OperatorRequest(name, address, phone, email, OperatorStatus.ACTIVE);
    }
}
