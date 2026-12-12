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
    @Mock OperatorRepository operators;
    OperatorService service;

    @BeforeEach void setUp() {
        service = new OperatorService(operators);
    }

    @Test void createNormalizesFieldsAndAlwaysUsesActiveStatus() {
        when(operators.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OperatorResponse result = service.create(new OperatorRequest("  Nhà   xe A ", "  Hà   Nội ",
                "+84901234567", " CONTACT@EXAMPLE.COM ", OperatorStatus.INACTIVE));

        assertThat(result.name()).isEqualTo("Nhà xe A");
        assertThat(result.address()).isEqualTo("Hà Nội");
        assertThat(result.phone()).isEqualTo("0901234567");
        assertThat(result.email()).isEqualTo("contact@example.com");
        assertThat(result.status()).isEqualTo(OperatorStatus.ACTIVE);
    }

    @Test void createRejectsDuplicateNameOrEmail() {
        when(operators.existsByNameIgnoreCase("Operator")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request("Operator", OperatorStatus.ACTIVE)))
                .isInstanceOf(DuplicateOperatorException.class);
        verify(operators, never()).saveAndFlush(any());
    }

    @Test void deactivationIsBlockedWhenOperationalDependenciesExist() {
        OperatorEntity current = current(OperatorStatus.ACTIVE);
        when(operators.findByIdForUpdate(7L)).thenReturn(Optional.of(current));
        when(operators.hasOperationalDependencies(7L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(7L, request("Operator", OperatorStatus.INACTIVE)))
                .isInstanceOf(OperatorInUseException.class);
        verify(operators, never()).saveAndFlush(any());
    }

    @Test void ordinaryUpdateDoesNotCheckOperationalDependencies() {
        when(operators.findByIdForUpdate(7L)).thenReturn(Optional.of(current(OperatorStatus.ACTIVE)));
        when(operators.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OperatorResponse result = service.update(7L, request("Renamed", OperatorStatus.ACTIVE));

        verify(operators, never()).hasOperationalDependencies(anyLong());
        verify(operators).existsNameExcluding("Renamed", 7L);
        verify(operators).existsEmailExcluding("contact@example.com", 7L);
        assertThat(result.name()).isEqualTo("Renamed");
        assertThat(result.createdAt()).isEqualTo(LocalDateTime.of(2026, 10, 24, 10, 0));
    }

    @Test void updateRejectsMissingOperatorAndMissingStatus() {
        when(operators.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(99L, request("Operator", OperatorStatus.ACTIVE)))
                .isInstanceOf(ResourceNotFoundException.class);

        when(operators.findByIdForUpdate(7L)).thenReturn(Optional.of(current(OperatorStatus.ACTIVE)));
        assertThatThrownBy(() -> service.update(7L, request("Operator", null)))
                .isInstanceOf(InvalidOperatorInputException.class);
    }

    @Test void validationRejectsInvalidContactAndOversizedQuery() {
        assertThatThrownBy(() -> service.create(new OperatorRequest("Operator", "Address",
                "+14155552671", "contact@example.com", null))).isInstanceOf(InvalidOperatorInputException.class);
        assertThatThrownBy(() -> service.create(new OperatorRequest("Operator", "Address",
                "0901234567", "invalid", null))).isInstanceOf(InvalidOperatorInputException.class);
        assertThatThrownBy(() -> service.search("x".repeat(101), null, PAGE))
                .isInstanceOf(InvalidOperatorInputException.class);
    }

    @Test void searchNormalizesBlankAndWhitespace() {
        when(operators.search("", "ACTIVE", PAGE)).thenReturn(Page.empty(PAGE));
        when(operators.search("nhà xe", "", PAGE)).thenReturn(Page.empty(PAGE));
        service.search("   ", OperatorStatus.ACTIVE, PAGE);
        service.search("  nhà   xe ", null, PAGE);
        verify(operators).search("", "ACTIVE", PAGE);
        verify(operators).search("nhà xe", "", PAGE);
    }

    private OperatorRequest request(String name, OperatorStatus status) {
        return new OperatorRequest(name, "Address", "0901234567", "contact@example.com", status);
    }

    private OperatorEntity current(OperatorStatus status) {
        OperatorEntity operator = new OperatorEntity("Operator", "Address", "0901234567", "contact@example.com", status);
        ReflectionTestUtils.setField(operator, "id", 7L);
        ReflectionTestUtils.setField(operator, "createdAt", LocalDateTime.of(2026, 10, 24, 10, 0));
        return operator;
    }
}
