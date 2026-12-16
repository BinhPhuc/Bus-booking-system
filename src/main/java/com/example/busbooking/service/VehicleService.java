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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final OperatorRepository operatorRepository;

    @Transactional(readOnly = true)
    public Page<VehicleResponse> search(String query, Long operatorId, VehicleStatus status, Pageable pageable) {
        if (operatorId != null && operatorId <= 0) {
            throw new BusinessException("operatorId must be a positive number");
        }
        return vehicleRepository.search(normalizeQuery(query), operatorId, status, pageable).map(VehicleResponse::from);
    }

    @Transactional
    public VehicleResponse create(VehicleRequest vehicleRequest) {
        VehicleRequest details = normalize(vehicleRequest);
        OperatorEntity operatorEntity = lockOperator(details.operatorId(), true);
        if (vehicleRepository.existsByLicensePlate(details.licensePlate())) {
            throw new DuplicateVehicleException();
        }
        return save(new VehicleEntity(operatorEntity, details.licensePlate(), details.vehicleType(),
                details.seatCapacity(), VehicleStatus.ACTIVE));
    }

    @Transactional
    public VehicleResponse update(Long vehicleId, VehicleRequest vehicleRequest) {
        if (vehicleId == null || vehicleId <= 0) {
            throw new ResourceNotFoundException("Vehicle not found with id: " + vehicleId);
        }
        VehicleEntity vehicleEntity = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + vehicleId));
        if (vehicleRequest == null || vehicleRequest.status() == null) {
            throw new BusinessException("status is required");
        }
        VehicleRequest details = normalize(vehicleRequest);
        boolean operatorChanged = !vehicleEntity.getOperator().getId().equals(details.operatorId());
        boolean needsActiveOperator = operatorChanged || details.status() != VehicleStatus.INACTIVE;
        OperatorEntity operatorEntity = lockOperator(details.operatorId(), needsActiveOperator);

        boolean identityChanged = operatorChanged
                || !vehicleEntity.getLicensePlate().equals(details.licensePlate())
                || !vehicleEntity.getVehicleType().equals(details.vehicleType());
        if (identityChanged && vehicleRepository.hasAnyTrips(vehicleId)) {
            throw new VehicleIdentityLockedException();
        }
        if (vehicleRepository.existsLicensePlateExcluding(details.licensePlate(), vehicleId)) {
            throw new DuplicateVehicleException();
        }
        boolean capacityChanged = vehicleEntity.getSeatCapacity() != details.seatCapacity();
        boolean leavesActive = vehicleEntity.getStatus() == VehicleStatus.ACTIVE
                && details.status() != VehicleStatus.ACTIVE;
        if ((capacityChanged || leavesActive) && vehicleRepository.hasOperationalTrips(vehicleId)) {
            throw new VehicleInUseException();
        }
        vehicleEntity.updateDetails(operatorEntity, details.licensePlate(), details.vehicleType(),
                details.seatCapacity(), details.status());
        return save(vehicleEntity);
    }

    private VehicleRequest normalize(VehicleRequest vehicleRequest) {
        if (vehicleRequest == null) throw new BusinessException("Vehicle data is required");
        if (vehicleRequest.operatorId() == null || vehicleRequest.operatorId() <= 0) {
            throw new BusinessException("operatorId must be a positive number");
        }
        String licensePlate = normalizeLicensePlate(vehicleRequest.licensePlate());
        String vehicleType = normalizeRequired(vehicleRequest.vehicleType(), "vehicleType", 50);
        if (vehicleRequest.seatCapacity() == null || vehicleRequest.seatCapacity() <= 0) {
            throw new BusinessException("seatCapacity must be positive");
        }
        return new VehicleRequest(vehicleRequest.operatorId(), licensePlate, vehicleType,
                vehicleRequest.seatCapacity(), vehicleRequest.status());
    }

    private OperatorEntity lockOperator(Long operatorId, boolean requireActive) {
        OperatorEntity operatorEntity = operatorRepository.findByIdForUpdate(operatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Operator not found with id: " + operatorId));
        if (requireActive && operatorEntity.getStatus() != OperatorStatus.ACTIVE) {
            throw new InactiveOperatorException();
        }
        return operatorEntity;
    }

    private VehicleResponse save(VehicleEntity vehicleEntity) {
        try {
            return VehicleResponse.from(vehicleRepository.saveAndFlush(vehicleEntity));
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
