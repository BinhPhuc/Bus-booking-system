package com.example.busbooking.service;

import com.example.busbooking.dto.vehicle.request.VehicleRequest;
import com.example.busbooking.dto.vehicle.response.VehicleResponse;
import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateVehicleException;
import com.example.busbooking.exception.InactiveOperatorException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.VehicleIdentityLockedException;
import com.example.busbooking.exception.VehicleInUseException;
import com.example.busbooking.repository.OperatorRepository;
import com.example.busbooking.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock VehicleRepository vehicles;
    @Mock OperatorRepository operators;
    VehicleService service;
    LocalDateTime createdAt = LocalDateTime.of(2026, 10, 24, 10, 0);

    @BeforeEach void setUp() { service = new VehicleService(vehicles, operators); }

    OperatorEntity operator(long id, OperatorStatus status) {
        OperatorEntity operator = new OperatorEntity("Operator " + id, "Address", "0901234567",
                "operator" + id + "@test.test", status);
        ReflectionTestUtils.setField(operator, "id", id);
        return operator;
    }

    VehicleEntity current(VehicleStatus status) {
        VehicleEntity vehicle = new VehicleEntity(operator(1L, OperatorStatus.ACTIVE), "51A123.45",
                "Giường nằm", 40, status);
        ReflectionTestUtils.setField(vehicle, "id", 7L);
        ReflectionTestUtils.setField(vehicle, "createdAt", createdAt);
        return vehicle;
    }

    VehicleRequest request(Long operatorId, String plate, String type, Integer capacity, VehicleStatus status) {
        return new VehicleRequest(operatorId, plate, type, capacity, status);
    }

    @Test void createNormalizesAndDefaultsToActive() {
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicles.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        VehicleResponse created = service.create(request(1L, " 51a 123.45 ", "  Giường   nằm ", 40, null));
        assertThat(created.licensePlate()).isEqualTo("51A123.45");
        assertThat(created.vehicleType()).isEqualTo("Giường nằm");
        assertThat(created.status()).isEqualTo(VehicleStatus.ACTIVE);
        verify(vehicles).existsByLicensePlate("51A123.45");
    }

    @Test void createRejectsInactiveOrMissingOperator() {
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.INACTIVE)));
        assertThatThrownBy(() -> service.create(request(1L, "51A", "Bus", 40, null)))
                .isInstanceOf(InactiveOperatorException.class);
        when(operators.findByIdForUpdate(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(request(2L, "51B", "Bus", 40, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(vehicles);
    }

    @Test void createRejectsDuplicateNormalizedPlate() {
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicles.existsByLicensePlate("51A12345")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request(1L, "51a 12345", "Bus", 40, null)))
                .isInstanceOf(DuplicateVehicleException.class);
        verify(vehicles, never()).saveAndFlush(any());
    }

    @Test void validatesRequiredFieldsAndPositiveCapacityBeforeRepositoryCalls() {
        assertThatThrownBy(() -> service.create(request(1L, " ", "Bus", 40, null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.create(request(1L, "51A", " ", 40, null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.create(request(1L, "51A", "Bus", 0, null))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(operators, vehicles);
    }

    @Test void referencedVehicleLocksOperatorPlateAndType() {
        when(vehicles.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operators.findByIdForUpdate(2L)).thenReturn(Optional.of(operator(2L, OperatorStatus.ACTIVE)));
        when(vehicles.hasAnyTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(7L, request(2L, "51B", "Limousine", 40, VehicleStatus.ACTIVE)))
                .isInstanceOf(VehicleIdentityLockedException.class);
        verify(vehicles, never()).saveAndFlush(any());
    }

    @Test void operationalTripBlocksCapacityAndLeavingActive() {
        when(vehicles.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicles.hasOperationalTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(7L,
                request(1L, "51A123.45", "Giường nằm", 44, VehicleStatus.ACTIVE)))
                .isInstanceOf(VehicleInUseException.class);
        assertThatThrownBy(() -> service.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.MAINTENANCE)))
                .isInstanceOf(VehicleInUseException.class);
        verify(vehicles, never()).saveAndFlush(any());
    }

    @Test void historicalTripsAllowCapacityAndStatusChanges() {
        when(vehicles.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicles.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        VehicleResponse updated = service.update(7L,
                request(1L, "51A123.45", "Giường nằm", 44, VehicleStatus.MAINTENANCE));
        assertThat(updated.seatCapacity()).isEqualTo(44);
        assertThat(updated.status()).isEqualTo(VehicleStatus.MAINTENANCE);
        assertThat(updated.createdAt()).isEqualTo(createdAt);
    }

    @Test void activationRequiresActiveOperatorButInactiveEditDoesNot() {
        when(vehicles.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.INACTIVE)));
        when(operators.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.INACTIVE)));
        assertThatThrownBy(() -> service.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.ACTIVE)))
                .isInstanceOf(InactiveOperatorException.class);

        when(vehicles.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(service.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.INACTIVE)).status())
                .isEqualTo(VehicleStatus.INACTIVE);
    }

    @Test void searchNormalizesQueryAndValidatesOperatorId() {
        when(vehicles.search("giường nằm", 1L, VehicleStatus.ACTIVE, PAGE)).thenReturn(Page.empty(PAGE));
        service.search("  giường   nằm ", 1L, VehicleStatus.ACTIVE, PAGE);
        verify(vehicles).search("giường nằm", 1L, VehicleStatus.ACTIVE, PAGE);
        assertThatThrownBy(() -> service.search(null, 0L, null, PAGE)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.search("x".repeat(101), null, null, PAGE)).isInstanceOf(BusinessException.class);
    }
}
