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
    @Mock VehicleRepository vehicleRepository;
    @Mock OperatorRepository operatorRepository;
    VehicleService vehicleService;
    LocalDateTime createdAt = LocalDateTime.of(2026, 10, 24, 10, 0);

    @BeforeEach void setUp() { vehicleService = new VehicleService(vehicleRepository, operatorRepository); }

    OperatorEntity operator(long id, OperatorStatus status) {
        OperatorEntity operatorEntity = new OperatorEntity("Operator " + id, "Address", "0901234567",
                "operator" + id + "@test.test", status);
        ReflectionTestUtils.setField(operatorEntity, "id", id);
        return operatorEntity;
    }

    VehicleEntity current(VehicleStatus status) {
        VehicleEntity vehicleEntity = new VehicleEntity(operator(1L, OperatorStatus.ACTIVE), "51A123.45",
                "Giường nằm", 40, status);
        ReflectionTestUtils.setField(vehicleEntity, "id", 7L);
        ReflectionTestUtils.setField(vehicleEntity, "createdAt", createdAt);
        return vehicleEntity;
    }

    VehicleRequest request(Long operatorId, String plate, String type, Integer capacity, VehicleStatus status) {
        return new VehicleRequest(operatorId, plate, type, capacity, status);
    }

    @Test void createNormalizesAndDefaultsToActive() {
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicleRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        VehicleResponse created = vehicleService.create(request(1L, " 51a 123.45 ", "  Giường   nằm ", 40, null));
        assertThat(created.licensePlate()).isEqualTo("51A123.45");
        assertThat(created.vehicleType()).isEqualTo("Giường nằm");
        assertThat(created.status()).isEqualTo(VehicleStatus.ACTIVE);
        verify(vehicleRepository).existsByLicensePlate("51A123.45");
    }

    @Test void createRejectsInactiveOrMissingOperator() {
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.INACTIVE)));
        assertThatThrownBy(() -> vehicleService.create(request(1L, "51A", "Bus", 40, null)))
                .isInstanceOf(InactiveOperatorException.class);
        when(operatorRepository.findByIdForUpdate(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> vehicleService.create(request(2L, "51B", "Bus", 40, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(vehicleRepository);
    }

    @Test void createRejectsDuplicateNormalizedPlate() {
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicleRepository.existsByLicensePlate("51A12345")).thenReturn(true);
        assertThatThrownBy(() -> vehicleService.create(request(1L, "51a 12345", "Bus", 40, null)))
                .isInstanceOf(DuplicateVehicleException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test void validatesRequiredFieldsAndPositiveCapacityBeforeRepositoryCalls() {
        assertThatThrownBy(() -> vehicleService.create(request(1L, " ", "Bus", 40, null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> vehicleService.create(request(1L, "51A", " ", 40, null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> vehicleService.create(request(1L, "51A", "Bus", 0, null))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(operatorRepository, vehicleRepository);
    }

    @Test void referencedVehicleLocksOperatorPlateAndType() {
        when(vehicleRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operatorRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(operator(2L, OperatorStatus.ACTIVE)));
        when(vehicleRepository.hasAnyTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> vehicleService.update(7L, request(2L, "51B", "Limousine", 40, VehicleStatus.ACTIVE)))
                .isInstanceOf(VehicleIdentityLockedException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test void operationalTripBlocksCapacityAndLeavingActive() {
        when(vehicleRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicleRepository.hasOperationalTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> vehicleService.update(7L,
                request(1L, "51A123.45", "Giường nằm", 44, VehicleStatus.ACTIVE)))
                .isInstanceOf(VehicleInUseException.class);
        assertThatThrownBy(() -> vehicleService.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.MAINTENANCE)))
                .isInstanceOf(VehicleInUseException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test void historicalTripsAllowCapacityAndStatusChanges() {
        when(vehicleRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.ACTIVE)));
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.ACTIVE)));
        when(vehicleRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        VehicleResponse updated = vehicleService.update(7L,
                request(1L, "51A123.45", "Giường nằm", 44, VehicleStatus.MAINTENANCE));
        assertThat(updated.seatCapacity()).isEqualTo(44);
        assertThat(updated.status()).isEqualTo(VehicleStatus.MAINTENANCE);
        assertThat(updated.createdAt()).isEqualTo(createdAt);
    }

    @Test void activationRequiresActiveOperatorButInactiveEditDoesNot() {
        when(vehicleRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(VehicleStatus.INACTIVE)));
        when(operatorRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(operator(1L, OperatorStatus.INACTIVE)));
        assertThatThrownBy(() -> vehicleService.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.ACTIVE)))
                .isInstanceOf(InactiveOperatorException.class);

        when(vehicleRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(vehicleService.update(7L,
                request(1L, "51A123.45", "Giường nằm", 40, VehicleStatus.INACTIVE)).status())
                .isEqualTo(VehicleStatus.INACTIVE);
    }

    @Test void searchNormalizesQueryAndValidatesOperatorId() {
        when(vehicleRepository.search("giường nằm", 1L, VehicleStatus.ACTIVE, PAGE)).thenReturn(Page.empty(PAGE));
        vehicleService.search("  giường   nằm ", 1L, VehicleStatus.ACTIVE, PAGE);
        verify(vehicleRepository).search("giường nằm", 1L, VehicleStatus.ACTIVE, PAGE);
        assertThatThrownBy(() -> vehicleService.search(null, 0L, null, PAGE)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> vehicleService.search("x".repeat(101), null, null, PAGE)).isInstanceOf(BusinessException.class);
    }
}
