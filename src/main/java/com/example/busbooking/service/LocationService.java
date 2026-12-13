package com.example.busbooking.service;

import com.example.busbooking.dto.location.request.LocationRequest;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateLocationException;
import com.example.busbooking.exception.LocationInUseException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.LocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@CacheConfig(cacheNames = "locations", cacheManager = "locationRedisCacheManager")
@RequiredArgsConstructor
public class LocationService {
    private static final String LIST_KEY = "'list:v1'";
    private final LocationRepository locationRepository;

    @Cacheable(key = LIST_KEY, condition = "@cachePolicy.isFullLocationList(#query)", sync = true)
    public List<LocationResponse> list(String query) {
        return search(query, Pageable.unpaged()).getContent();
    }

    public Page<LocationResponse> search(String query, Pageable pageable) {
        return locationRepository.search(normalizeQuery(query), pageable).map(LocationResponse::from);
    }

    @Transactional
    @CacheEvict(key = LIST_KEY)
    public LocationResponse create(LocationRequest locationRequest) {
        LocationRequest details = normalize(locationRequest);
        if (locationRepository.existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase(
                details.name(), details.province(), details.address())) {
            throw new DuplicateLocationException();
        }
        return save(new LocationEntity(details.name(), details.province(), details.address()));
    }

    @Transactional
    @CacheEvict(key = LIST_KEY)
    public LocationResponse update(Long locationId, LocationRequest locationRequest) {
        if (locationId == null || locationId <= 0) {
            throw new ResourceNotFoundException("Location not found with id: " + locationId);
        }
        LocationEntity locationEntity = locationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found with id: " + locationId));
        LocationRequest details = normalize(locationRequest);
        if (locationRepository.existsDuplicateExcluding(
                details.name(), details.province(), details.address(), locationId)) {
            throw new DuplicateLocationException();
        }
        locationEntity.updateDetails(details.name(), details.province(), details.address());
        return save(locationEntity);
    }

    @Transactional
    @CacheEvict(key = LIST_KEY)
    public void delete(Long locationId) {
        try {
            if (locationId == null || locationId <= 0 || locationRepository.deleteLocationById(locationId) == 0) {
                throw new ResourceNotFoundException("Location not found with id: " + locationId);
            }
        } catch (DataIntegrityViolationException error) {
            throw new LocationInUseException();
        }
    }

    private LocationResponse save(LocationEntity locationEntity) {
        LocationEntity saved;
        try {
            saved = locationRepository.saveAndFlush(locationEntity);
        } catch (DataIntegrityViolationException error) {
            // A concurrent request can insert the same location after the duplicate check.
            throw new DuplicateLocationException();
        }
        return LocationResponse.from(saved);
    }

    private LocationRequest normalize(LocationRequest locationRequest) {
        if (locationRequest == null) {
            throw new BusinessException("Location data is required");
        }
        String name = normalizeRequired(locationRequest.name(), "name", 100);
        String province = normalizeRequired(locationRequest.province(), "province", 100);
        String address = normalizeRequired(locationRequest.address(), "address", 255);
        return new LocationRequest(name, province, address);
    }

    private String normalizeQuery(String query) {
        if (query == null || query.isBlank()) return "";
        String normalized = normalizeWhitespace(query);
        if (normalized.length() > 100) {
            throw new BusinessException("Location search query must not exceed 100 characters");
        }
        return normalized;
    }

    private String normalizeRequired(String value, String field, int maxLength) {
        if (value == null) throw new BusinessException(field + " is required");
        String normalized = normalizeWhitespace(value);
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new BusinessException(field + " must contain between 1 and " + maxLength + " characters");
        }
        return normalized;
    }

    private String normalizeWhitespace(String value) {
        return value.strip().replaceAll("\\s+", " ");
    }
}
