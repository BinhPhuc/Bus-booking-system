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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperatorService {
    private final OperatorRepository operators;

    public OperatorService(OperatorRepository operators) {
        this.operators = operators;
    }

    @Transactional(readOnly = true)
    public Page<OperatorResponse> search(String query, OperatorStatus status, Pageable pageable) {
        String statusFilter = status == null ? "" : status.name();
        return operators.search(OperatorInputPolicy.query(query), statusFilter, pageable)
                .map(OperatorResponse::from);
    }

    @Transactional
    public OperatorResponse create(OperatorRequest request) {
        OperatorRequest details = normalize(request);
        if (operators.existsByNameIgnoreCase(details.name()) || operators.existsByEmail(details.email())) {
            throw new DuplicateOperatorException();
        }
        return save(new OperatorEntity(details.name(), details.address(), details.phone(), details.email(),
                OperatorStatus.ACTIVE));
    }

    @Transactional
    public OperatorResponse update(Long operatorId, OperatorRequest request) {
        if (operatorId == null || operatorId <= 0) {
            throw new ResourceNotFoundException("Operator not found with id: " + operatorId);
        }
        OperatorEntity operator = operators.findByIdForUpdate(operatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Operator not found with id: " + operatorId));
        if (request == null || request.status() == null) {
            throw new InvalidOperatorInputException("status", "status is required");
        }
        OperatorRequest details = normalize(request);
        if (operators.existsNameExcluding(details.name(), operatorId)
                || operators.existsEmailExcluding(details.email(), operatorId)) {
            throw new DuplicateOperatorException();
        }
        if (operator.getStatus() == OperatorStatus.ACTIVE && details.status() == OperatorStatus.INACTIVE
                && operators.hasOperationalDependencies(operatorId)) {
            throw new OperatorInUseException();
        }
        operator.updateDetails(details.name(), details.address(), details.phone(), details.email(), details.status());
        return save(operator);
    }

    private OperatorResponse save(OperatorEntity operator) {
        try {
            return OperatorResponse.from(operators.saveAndFlush(operator));
        } catch (DataIntegrityViolationException error) {
            throw new DuplicateOperatorException();
        }
    }

    private OperatorRequest normalize(OperatorRequest request) {
        if (request == null) {
            throw new InvalidOperatorInputException("request", "Operator data is required");
        }
        return new OperatorRequest(
                OperatorInputPolicy.text(request.name(), "name", 150),
                OperatorInputPolicy.text(request.address(), "address", 255),
                OperatorInputPolicy.phone(request.phone()),
                OperatorInputPolicy.email(request.email()),
                request.status());
    }
}
