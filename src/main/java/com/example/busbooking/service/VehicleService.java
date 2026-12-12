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
import com.example.busbooking.util.DatabaseConstraints;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Service
public class VehicleService {
    private final VehicleRepository vehicles;
    private final OperatorRepository operators;

    public VehicleService(VehicleRepository vehicles, OperatorRepository operators) {
        this.vehicles = vehicles;
        this.operators = operators;
    }

    @Transactional(readOnly = true)
    public Page<VehicleResponse> search(String query, Long operatorId, VehicleStatus status, Pageable pageable) {
        if (operatorId != null && operatorId <= 0) {
            throw new BusinessException("operatorId must be a positive number");
        }
        return vehicles.search(normalizeQuery(query), operatorId, status, pageable).map(VehicleResponse::from);
    }

    @Transactional
    public VehicleResponse create(VehicleRequest request) {
        VehicleRequest details = normalize(request);
        OperatorEntity operator = lockOperator(details.operatorId(), true);
        if (vehicles.existsByLicensePlate(details.licensePlate())) {
            throw new DuplicateVehicleException();
        }
        return save(new VehicleEntity(operator, details.licensePlate(), details.vehicleType(),
                details.seatCapacity(), VehicleStatus.ACTIVE));
    }

    @Transactional
    public VehicleResponse update(Long vehicleId, VehicleRequest request) {
        if (vehicleId == null || vehicleId <= 0) {
            throw new ResourceNotFoundException("Vehicle not found with id: " + vehicleId);
        }
        VehicleEntity vehicle = vehicles.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + vehicleId));
        if (request == null || request.status() == null) {
            throw new BusinessException("status is required");
        }
        VehicleRequest details = normalize(request);
        boolean operatorChanged = !vehicle.getOperator().getId().equals(details.operatorId());
        boolean needsActiveOperator = operatorChanged || details.status() != VehicleStatus.INACTIVE;
        OperatorEntity operator = lockOperator(details.operatorId(), needsActiveOperator);

        boolean identityChanged = operatorChanged
                || !vehicle.getLicensePlate().equals(details.licensePlate())
                || !vehicle.getVehicleType().equals(details.vehicleType());
        if (identityChanged && vehicles.hasAnyTrips(vehicleId)) {
            throw new VehicleIdentityLockedException();
        }
        if (vehicles.existsLicensePlateExcluding(details.licensePlate(), vehicleId)) {
            throw new DuplicateVehicleException();
        }
        boolean capacityChanged = vehicle.getSeatCapacity() != details.seatCapacity();
        boolean leavesActive = vehicle.getStatus() == VehicleStatus.ACTIVE && details.status() != VehicleStatus.ACTIVE;
        if ((capacityChanged || leavesActive) && vehicles.hasOperationalTrips(vehicleId)) {
            throw new VehicleInUseException();
        }
        vehicle.updateDetails(operator, details.licensePlate(), details.vehicleType(),
                details.seatCapacity(), details.status());
        return save(vehicle);
    }

    private VehicleRequest normalize(VehicleRequest request) {
        if (request == null) throw new BusinessException("Vehicle data is required");
        if (request.operatorId() == null || request.operatorId() <= 0) {
            throw new BusinessException("operatorId must be a positive number");
        }
        String licensePlate = normalizeLicensePlate(request.licensePlate());
        String vehicleType = normalizeRequired(request.vehicleType(), "vehicleType", 50);
        if (request.seatCapacity() == null || request.seatCapacity() <= 0) {
            throw new BusinessException("seatCapacity must be positive");
        }
        return new VehicleRequest(request.operatorId(), licensePlate, vehicleType, request.seatCapacity(), request.status());
    }

    private OperatorEntity lockOperator(Long operatorId, boolean requireActive) {
        OperatorEntity operator = operators.findByIdForUpdate(operatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Operator not found with id: " + operatorId));
        if (requireActive && operator.getStatus() != OperatorStatus.ACTIVE) {
            throw new InactiveOperatorException();
        }
        return operator;
    }

    private VehicleResponse save(VehicleEntity vehicle) {
        try {
            return VehicleResponse.from(vehicles.saveAndFlush(vehicle));
        } catch (DataIntegrityViolationException error) {
            if (DatabaseConstraints.isUniqueViolation(error, "uk_vehicles_license_plate")) {
                throw new DuplicateVehicleException();
            }
            throw error;
        }
    }

    private String normalizeLicensePlate(String value) {
        if (value == null) throw new BusinessException("licensePlate is required");
        String normalized = value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > 20) {
            throw new BusinessException("licensePlate must contain between 1 and 20 characters after normalization");
        }
        return normalized;
    }

    private String normalizeRequired(String value, String field, int maxLength) {
        if (value == null) throw new BusinessException(field + " is required");
        String normalized = value.strip().replaceAll("\\s+", " ");
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new BusinessException(field + " must contain between 1 and " + maxLength + " characters");
        }
        return normalized;
    }

    private String normalizeQuery(String value) {
        if (value == null || value.isBlank()) return "";
        String normalized = value.strip().replaceAll("\\s+", " ");
        if (normalized.length() > 100) throw new BusinessException("Vehicle search query must not exceed 100 characters");
        return normalized;
    }
}
