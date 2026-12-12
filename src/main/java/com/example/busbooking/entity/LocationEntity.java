package com.example.busbooking.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "locations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LocationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 100)
    private String province;

    @Column(nullable = false, length = 255)
    private String address;

    public LocationEntity(String name, String province, String address) {
        updateDetails(name, province, address);
    }

    public void updateDetails(String name, String province, String address) {
        this.name = name;
        this.province = province;
        this.address = address;
    }
}
