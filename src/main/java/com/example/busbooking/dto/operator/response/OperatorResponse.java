package com.example.busbooking.dto.operator.response;

import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.enums.OperatorStatus;
import java.time.LocalDateTime;

public record OperatorResponse(Long id, String name, String address, String phone, String email,
                               OperatorStatus status, LocalDateTime createdAt) {
    public static OperatorResponse from(OperatorEntity operator) {
        return new OperatorResponse(operator.getId(), operator.getName(), operator.getAddress(), operator.getPhone(),
                operator.getEmail(), operator.getStatus(), operator.getCreatedAt());
    }
}
