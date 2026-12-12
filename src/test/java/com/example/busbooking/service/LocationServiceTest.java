package com.example.busbooking.service;

import com.example.busbooking.cache.LocationListCache;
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
    @Mock LocationRepository locations;
    @Mock LocationListCache listCache;
    LocationService service;

    @BeforeEach void setUp() {
        service = new LocationService(locations, listCache);
    }

    @Test void createNormalizesWhitespaceBeforeCheckingAndSaving() {
        when(locations.saveAndFlush(any())).thenAnswer(invocation -> {
            LocationEntity entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 1L);
            return entity;
        });

        LocationResponse result = service.create(new LocationRequest(
                "  Bến   xe Miền Đông ", " TP.   Hồ Chí Minh ", " 292  Đinh Bộ Lĩnh "));

        assertThat(result).isEqualTo(new LocationResponse(1L, "Bến xe Miền Đông", "TP. Hồ Chí Minh", "292 Đinh Bộ Lĩnh"));
        verify(locations).existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase(
                "Bến xe Miền Đông", "TP. Hồ Chí Minh", "292 Đinh Bộ Lĩnh");
        verify(listCache).invalidateAfterCommit();
    }

    @Test void createRejectsDuplicate() {
        when(locations.existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase("A", "B", "C"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.create(new LocationRequest("A", "B", "C")))
                .isInstanceOf(DuplicateLocationException.class);
        verify(locations, never()).saveAndFlush(any());
        verifyNoInteractions(listCache);
    }

    @Test void updateExcludesCurrentIdFromDuplicateCheck() {
        LocationEntity existing = new LocationEntity("Old", "Old", "Old");
        ReflectionTestUtils.setField(existing, "id", 7L);
        when(locations.findById(7L)).thenReturn(Optional.of(existing));
        when(locations.saveAndFlush(existing)).thenReturn(existing);

        LocationResponse result = service.update(7L, new LocationRequest("New", "Province", "Address"));

        assertThat(result).isEqualTo(new LocationResponse(7L, "New", "Province", "Address"));
        verify(locations).existsDuplicateExcluding("New", "Province", "Address", 7L);
        verify(listCache).invalidateAfterCommit();
    }

    @Test void updateRejectsMissingLocation() {
        when(locations.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, new LocationRequest("A", "B", "C")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(locations, never()).saveAndFlush(any());
    }

    @Test void searchTreatsBlankAsAllAndRejectsOverOneHundredCharacters() {
        when(locations.search("", PAGE)).thenReturn(Page.empty(PAGE));
        service.search("   ", PAGE);
        verify(locations).search("", PAGE);
        verifyNoInteractions(listCache);

        assertThatThrownBy(() -> service.search("x".repeat(101), PAGE))
                .isInstanceOf(BusinessException.class);
    }

    @Test void validationUsesNormalizedLengthAndRejectsBlankFields() {
        when(locations.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.create(new LocationRequest("A".repeat(100), "B", "C"));
        assertThatThrownBy(() -> service.create(new LocationRequest("A".repeat(101), "B", "C")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.create(new LocationRequest(" \t ", "B", "C")))
                .isInstanceOf(BusinessException.class);
    }
}
