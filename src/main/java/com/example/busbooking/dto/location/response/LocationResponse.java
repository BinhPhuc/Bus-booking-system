package com.example.busbooking.dto.location.response;

import com.example.busbooking.entity.LocationEntity;

public record LocationResponse(Long id, String name, String province, String address) {
    public static LocationResponse from(LocationEntity entity) {
        return new LocationResponse(entity.getId(), entity.getName(), entity.getProvince(), entity.getAddress());
    }
}
