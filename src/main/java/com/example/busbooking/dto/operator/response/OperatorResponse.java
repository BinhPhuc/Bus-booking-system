package com.example.busbooking.dto.operator.response;

import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.enums.OperatorStatus;
import java.time.LocalDateTime;

public record OperatorResponse(Long id, String name, String address, String phone, String email,
                               OperatorStatus status, LocalDateTime createdAt) {
    public static OperatorResponse from(OperatorEntity operatorEntity) {
        return new OperatorResponse(operatorEntity.getId(), operatorEntity.getName(), operatorEntity.getAddress(),
                operatorEntity.getPhone(), operatorEntity.getEmail(),
                operatorEntity.getStatus(), operatorEntity.getCreatedAt());
    }
}
