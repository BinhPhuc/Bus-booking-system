package com.example.busbooking.service;

import com.example.busbooking.dto.operator.request.OperatorRequest;
import com.example.busbooking.dto.operator.response.OperatorResponse;
import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.exception.DuplicateOperatorException;
import com.example.busbooking.exception.InvalidOperatorInputException;
import com.example.busbooking.exception.OperatorInUseException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.OperatorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OperatorService {
    private final OperatorRepository operatorRepository;

    @Transactional(readOnly = true)
    public Page<OperatorResponse> search(String query, OperatorStatus status, Pageable pageable) {
        String statusFilter = status == null ? "" : status.name();
        return operatorRepository.search(OperatorInputPolicy.query(query), statusFilter, pageable)
                .map(OperatorResponse::from);
    }

    @Transactional
    public OperatorResponse create(OperatorRequest operatorRequest) {
        OperatorRequest details = normalize(operatorRequest);
        if (operatorRepository.existsByNameIgnoreCase(details.name())
                || operatorRepository.existsByEmail(details.email())) {
            throw new DuplicateOperatorException();
        }
        return save(new OperatorEntity(details.name(), details.address(), details.phone(), details.email(),
                OperatorStatus.ACTIVE));
    }

    @Transactional
    public OperatorResponse update(Long operatorId, OperatorRequest operatorRequest) {
        if (operatorId == null || operatorId <= 0) {
            throw new ResourceNotFoundException("Operator not found with id: " + operatorId);
        }
        OperatorEntity operatorEntity = operatorRepository.findByIdForUpdate(operatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Operator not found with id: " + operatorId));
        if (operatorRequest == null || operatorRequest.status() == null) {
            throw new InvalidOperatorInputException("status", "status is required");
        }
        OperatorRequest details = normalize(operatorRequest);
        if (operatorRepository.existsNameExcluding(details.name(), operatorId)
                || operatorRepository.existsEmailExcluding(details.email(), operatorId)) {
            throw new DuplicateOperatorException();
        }
        if (operatorEntity.getStatus() == OperatorStatus.ACTIVE && details.status() == OperatorStatus.INACTIVE
                && operatorRepository.hasOperationalDependencies(operatorId)) {
            throw new OperatorInUseException();
        }
        operatorEntity.updateDetails(details.name(), details.address(), details.phone(),
                details.email(), details.status());
        return save(operatorEntity);
    }

    private OperatorResponse save(OperatorEntity operatorEntity) {
        try {
            return OperatorResponse.from(operatorRepository.saveAndFlush(operatorEntity));
        } catch (DataIntegrityViolationException error) {
            throw new DuplicateOperatorException();
        }
    }

    private OperatorRequest normalize(OperatorRequest operatorRequest) {
        if (operatorRequest == null) {
            throw new InvalidOperatorInputException("request", "Operator data is required");
        }
        return new OperatorRequest(
                OperatorInputPolicy.text(operatorRequest.name(), "name", 150),
                OperatorInputPolicy.text(operatorRequest.address(), "address", 255),
                OperatorInputPolicy.phone(operatorRequest.phone()),
                OperatorInputPolicy.email(operatorRequest.email()),
                operatorRequest.status());
    }
}
