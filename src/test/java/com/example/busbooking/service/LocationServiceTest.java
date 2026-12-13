package com.example.busbooking.service;

import com.example.busbooking.dto.location.request.LocationRequest;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateLocationException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.LocationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock LocationRepository locationRepository;
    LocationService locationService;

    @BeforeEach void setUp() {
        locationService = new LocationService(locationRepository);
    }

    @Test void createNormalizesWhitespaceBeforeCheckingAndSaving() {
        when(locationRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            LocationEntity locationEntity = invocation.getArgument(0);
            ReflectionTestUtils.setField(locationEntity, "id", 1L);
            return locationEntity;
        });

        LocationResponse locationResponse = locationService.create(new LocationRequest(
                "  Bến   xe Miền Đông ", " TP.   Hồ Chí Minh ", " 292  Đinh Bộ Lĩnh "));

        assertThat(locationResponse).isEqualTo(new LocationResponse(1L, "Bến xe Miền Đông", "TP. Hồ Chí Minh", "292 Đinh Bộ Lĩnh"));
        verify(locationRepository).existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase(
                "Bến xe Miền Đông", "TP. Hồ Chí Minh", "292 Đinh Bộ Lĩnh");
    }

    @Test void createRejectsDuplicate() {
        when(locationRepository.existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase("A", "B", "C"))
                .thenReturn(true);

        assertThatThrownBy(() -> locationService.create(new LocationRequest("A", "B", "C")))
                .isInstanceOf(DuplicateLocationException.class);
        verify(locationRepository, never()).saveAndFlush(any());
    }

    @Test void updateExcludesCurrentIdFromDuplicateCheck() {
        LocationEntity existing = new LocationEntity("Old", "Old", "Old");
        ReflectionTestUtils.setField(existing, "id", 7L);
        when(locationRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(locationRepository.saveAndFlush(existing)).thenReturn(existing);

        LocationResponse locationResponse = locationService.update(7L, new LocationRequest("New", "Province", "Address"));

        assertThat(locationResponse).isEqualTo(new LocationResponse(7L, "New", "Province", "Address"));
        verify(locationRepository).existsDuplicateExcluding("New", "Province", "Address", 7L);
    }

    @Test void updateRejectsMissingLocation() {
        when(locationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> locationService.update(99L, new LocationRequest("A", "B", "C")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(locationRepository, never()).saveAndFlush(any());
    }

    @Test void searchTreatsBlankAsAllAndRejectsOverOneHundredCharacters() {
        when(locationRepository.search("", PAGE)).thenReturn(Page.empty(PAGE));
        locationService.search("   ", PAGE);
        verify(locationRepository).search("", PAGE);

        assertThatThrownBy(() -> locationService.search("x".repeat(101), PAGE))
                .isInstanceOf(BusinessException.class);
    }

    @Test void validationUsesNormalizedLengthAndRejectsBlankFields() {
        when(locationRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        locationService.create(new LocationRequest("A".repeat(100), "B", "C"));
        assertThatThrownBy(() -> locationService.create(new LocationRequest("A".repeat(101), "B", "C")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> locationService.create(new LocationRequest(" \t ", "B", "C")))
                .isInstanceOf(BusinessException.class);
    }
}
