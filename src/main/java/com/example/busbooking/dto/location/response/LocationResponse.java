package com.example.busbooking.dto.location.response;

import com.example.busbooking.entity.LocationEntity;

public record LocationResponse(Long id, String name, String province, String address) {
    public static LocationResponse from(LocationEntity locationEntity) {
        return new LocationResponse(locationEntity.getId(), locationEntity.getName(),
                locationEntity.getProvince(), locationEntity.getAddress());
    }
}
