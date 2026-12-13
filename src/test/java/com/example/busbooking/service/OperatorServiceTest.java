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
class OperatorServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock OperatorRepository operatorRepository;
    OperatorService operatorService;

    @BeforeEach void setUp() {
        operatorService = new OperatorService(operatorRepository);
    }

    @Test void createNormalizesFieldsAndAlwaysUsesActiveStatus() {
        when(operatorRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OperatorResponse operatorResponse = operatorService.create(new OperatorRequest("  Nhà   xe A ", "  Hà   Nội ",
                "+84901234567", " CONTACT@EXAMPLE.COM ", OperatorStatus.INACTIVE));

        assertThat(operatorResponse.name()).isEqualTo("Nhà xe A");
        assertThat(operatorResponse.address()).isEqualTo("Hà Nội");
        assertThat(operatorResponse.phone()).isEqualTo("0901234567");
        assertThat(operatorResponse.email()).isEqualTo("contact@example.com");
        assertThat(operatorResponse.status()).isEqualTo(OperatorStatus.ACTIVE);
    }

    @Test void createRejectsDuplicateNameOrEmail() {
        when(operatorRepository.existsByNameIgnoreCase("Operator")).thenReturn(true);
        assertThatThrownBy(() -> operatorService.create(request("Operator", OperatorStatus.ACTIVE)))
                .isInstanceOf(DuplicateOperatorException.class);
        verify(operatorRepository, never()).saveAndFlush(any());
    }

    @Test void deactivationIsBlockedWhenOperationalDependenciesExist() {
        OperatorEntity current = current(OperatorStatus.ACTIVE);
        when(operatorRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current));
        when(operatorRepository.hasOperationalDependencies(7L)).thenReturn(true);

        assertThatThrownBy(() -> operatorService.update(7L, request("Operator", OperatorStatus.INACTIVE)))
                .isInstanceOf(OperatorInUseException.class);
        verify(operatorRepository, never()).saveAndFlush(any());
    }

    @Test void ordinaryUpdateDoesNotCheckOperationalDependencies() {
        when(operatorRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(OperatorStatus.ACTIVE)));
        when(operatorRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OperatorResponse operatorResponse = operatorService.update(7L, request("Renamed", OperatorStatus.ACTIVE));

        verify(operatorRepository, never()).hasOperationalDependencies(anyLong());
        verify(operatorRepository).existsNameExcluding("Renamed", 7L);
        verify(operatorRepository).existsEmailExcluding("contact@example.com", 7L);
        assertThat(operatorResponse.name()).isEqualTo("Renamed");
        assertThat(operatorResponse.createdAt()).isEqualTo(LocalDateTime.of(2026, 10, 24, 10, 0));
    }

    @Test void updateRejectsMissingOperatorAndMissingStatus() {
        when(operatorRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> operatorService.update(99L, request("Operator", OperatorStatus.ACTIVE)))
                .isInstanceOf(ResourceNotFoundException.class);

        when(operatorRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(OperatorStatus.ACTIVE)));
        assertThatThrownBy(() -> operatorService.update(7L, request("Operator", null)))
                .isInstanceOf(InvalidOperatorInputException.class);
    }

    @Test void validationRejectsInvalidContactAndOversizedQuery() {
        assertThatThrownBy(() -> operatorService.create(new OperatorRequest("Operator", "Address",
                "+14155552671", "contact@example.com", null))).isInstanceOf(InvalidOperatorInputException.class);
        assertThatThrownBy(() -> operatorService.create(new OperatorRequest("Operator", "Address",
                "0901234567", "invalid", null))).isInstanceOf(InvalidOperatorInputException.class);
        assertThatThrownBy(() -> operatorService.search("x".repeat(101), null, PAGE))
                .isInstanceOf(InvalidOperatorInputException.class);
    }

    @Test void searchNormalizesBlankAndWhitespace() {
        when(operatorRepository.search("", "ACTIVE", PAGE)).thenReturn(Page.empty(PAGE));
        when(operatorRepository.search("nhà xe", "", PAGE)).thenReturn(Page.empty(PAGE));
        operatorService.search("   ", OperatorStatus.ACTIVE, PAGE);
        operatorService.search("  nhà   xe ", null, PAGE);
        verify(operatorRepository).search("", "ACTIVE", PAGE);
        verify(operatorRepository).search("nhà xe", "", PAGE);
    }

    private OperatorRequest request(String name, OperatorStatus status) {
        return new OperatorRequest(name, "Address", "0901234567", "contact@example.com", status);
    }

    private OperatorEntity current(OperatorStatus status) {
        OperatorEntity operatorEntity = new OperatorEntity("Operator", "Address", "0901234567", "contact@example.com", status);
        ReflectionTestUtils.setField(operatorEntity, "id", 7L);
        ReflectionTestUtils.setField(operatorEntity, "createdAt", LocalDateTime.of(2026, 10, 24, 10, 0));
        return operatorEntity;
    }
}
