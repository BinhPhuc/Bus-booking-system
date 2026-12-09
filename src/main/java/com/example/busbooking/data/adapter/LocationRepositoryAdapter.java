package com.example.busbooking.data.adapter;

import com.example.busbooking.business.port.repository.LocationRepository;
import com.example.busbooking.data.cache.LocationListCache;
import com.example.busbooking.data.entity.LocationEntity;
import com.example.busbooking.data.mapper.LocationPersistenceMapper;
import com.example.busbooking.data.repository.SpringDataLocationRepository;
import com.example.busbooking.domain.exception.DuplicateLocationException;
import com.example.busbooking.domain.exception.LocationInUseException;
import com.example.busbooking.domain.exception.ResourceNotFoundException;
import com.example.busbooking.domain.model.Location;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Optional;

@Component
public class LocationRepositoryAdapter implements LocationRepository {
    private final SpringDataLocationRepository repository;
    private final LocationPersistenceMapper mapper;
    private final LocationListCache listCache;

    public LocationRepositoryAdapter(SpringDataLocationRepository repository, LocationPersistenceMapper mapper,
                                     LocationListCache listCache) {
        this.repository = repository;
        this.mapper = mapper;
        this.listCache = listCache;
    }

    @Override
    public Page<Location> search(String query, Pageable pageable) {
        if (query.isEmpty() && pageable.isUnpaged() && pageable.getSort().isUnsorted()
                && !TransactionSynchronizationManager.isActualTransactionActive()) {
            return new PageImpl<>(listCache.get(() -> searchDatabase(query, pageable).getContent()));
        }
        return searchDatabase(query, pageable);
    }

    private Page<Location> searchDatabase(String query, Pageable pageable) {
        return repository.search(query, pageable).map(mapper::toDomain);
    }

    @Override
    public Optional<Location> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public boolean existsByIdentity(String name, String province, String address, Long excludedId) {
        if (excludedId == null) {
            return repository.existsByNameIgnoreCaseAndProvinceIgnoreCaseAndAddressIgnoreCase(name, province, address);
        }
        return repository.existsDuplicateExcluding(name, province, address, excludedId);
    }

    @Override
    public Location save(Location location) {
        LocationEntity entity = location.id() == null
                ? new LocationEntity(location.name(), location.province(), location.address())
                : repository.findById(location.id()).orElseThrow(() ->
                        new ResourceNotFoundException("Location not found with id: " + location.id()));
        entity.updateDetails(location.name(), location.province(), location.address());
        Location saved;
        try {
            saved = mapper.toDomain(repository.saveAndFlush(entity));
        } catch (DataIntegrityViolationException error) {
            throw new DuplicateLocationException();
        }
        listCache.invalidateAfterCommit();
        return saved;
    }

    @Override
    public boolean deleteById(Long id) {
        int deleted;
        try {
            deleted = repository.deleteLocationById(id);
        } catch (DataIntegrityViolationException error) {
            throw new LocationInUseException();
        }
        if (deleted == 0) {
            return false;
        }
        listCache.invalidateAfterCommit();
        return true;
    }
}
