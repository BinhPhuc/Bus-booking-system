package com.example.busbooking.service;

import com.example.busbooking.cache.LocationListCache;
import com.example.busbooking.dto.location.request.LocationRequest;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateLocationException;
import com.example.busbooking.exception.LocationInUseException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.LocationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class LocationService {
    private final LocationRepository locations;
    private final LocationListCache listCache;

    public LocationService(LocationRepository locations, LocationListCache listCache) {
        this.locations = locations;
        this.listCache = listCache;
    }

    public Page<LocationResponse> search(String query, Pageable pageable) {
        String normalizedQuery = normalizeQuery(query);
        if (normalizedQuery.isEmpty() && pageable.isUnpaged() && pageable.getSort().isUnsorted()
                && !TransactionSynchronizationManager.isActualTransactionActive()) {
            return new PageImpl<>(listCache.get(() -> searchDatabase(normalizedQuery, pageable).getContent()));
        }
        return searchDatabase(normalizedQuery, pageable);
    }

    private Page<LocationResponse> searchDatabase(String query, Pageable pageable) {
        return locations.search(query, pageable).map(LocationResponse::from);
    }

    @Transactional
    public LocationResponse create(LocationRequest request) {
        LocationRequest details = normalize(request);
        if (locations.existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase(
                details.name(), details.province(), details.address())) {
            throw new DuplicateLocationException();
        }
        return save(new LocationEntity(details.name(), details.province(), details.address()));
    }

    @Transactional
    public LocationResponse update(Long locationId, LocationRequest request) {
        if (locationId == null || locationId <= 0) {
            throw new ResourceNotFoundException("Location not found with id: " + locationId);
        }
        LocationEntity location = locations.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found with id: " + locationId));
        LocationRequest details = normalize(request);
        if (locations.existsDuplicateExcluding(details.name(), details.province(), details.address(), locationId)) {
            throw new DuplicateLocationException();
        }
        location.updateDetails(details.name(), details.province(), details.address());
        return save(location);
    }

    @Transactional
    public void delete(Long locationId) {
        try {
            if (locationId == null || locationId <= 0 || locations.deleteLocationById(locationId) == 0) {
                throw new ResourceNotFoundException("Location not found with id: " + locationId);
            }
        } catch (DataIntegrityViolationException error) {
            throw new LocationInUseException();
        }
        listCache.invalidateAfterCommit();
    }

    private LocationResponse save(LocationEntity location) {
        LocationEntity saved;
        try {
            saved = locations.saveAndFlush(location);
        } catch (DataIntegrityViolationException error) {
            // A concurrent request can insert the same location after the duplicate check.
            throw new DuplicateLocationException();
        }
        listCache.invalidateAfterCommit();
        return LocationResponse.from(saved);
    }

    private LocationRequest normalize(LocationRequest request) {
        if (request == null) {
            throw new BusinessException("Location data is required");
        }
        String name = normalizeRequired(request.name(), "name", 100);
        String province = normalizeRequired(request.province(), "province", 100);
        String address = normalizeRequired(request.address(), "address", 255);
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
