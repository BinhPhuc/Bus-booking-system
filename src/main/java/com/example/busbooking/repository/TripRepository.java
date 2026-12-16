package com.example.busbooking.repository;

import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.enums.TripStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Optional;

public interface TripRepository extends JpaRepository<TripEntity, Long> {

    @Query(value = """
        SELECT t FROM TripEntity t
        JOIN FETCH t.route r
        JOIN FETCH r.origin
        JOIN FETCH r.destination
        JOIN FETCH t.vehicle v
        JOIN FETCH v.operator
        WHERE (:routeId is null OR t.route.id = :routeId)
          AND (:status is null OR t.status = :status)
          AND (cast(:start as LocalDateTime) is null OR (t.departureTime >= :start AND t.departureTime < :end))
        ORDER BY t.departureTime ASC, t.id ASC
        """, countQuery = """
        SELECT count(t) FROM TripEntity t
        JOIN t.route r
        JOIN r.origin
        JOIN r.destination
        JOIN t.vehicle v
        JOIN v.operator
        WHERE (:routeId is null OR t.route.id = :routeId)
          AND (:status is null OR t.status = :status)
          AND (cast(:start as LocalDateTime) is null OR (t.departureTime >= :start AND t.departureTime < :end))
        """)
    Page<TripEntity> findForAdmin(Long routeId, TripStatus status,
                                  LocalDateTime start, LocalDateTime end, Pageable pageable);

    @Query(value = """
        SELECT t FROM TripEntity t
        JOIN FETCH t.route r
        JOIN FETCH r.origin
        JOIN FETCH r.destination
        JOIN FETCH t.vehicle v
        JOIN FETCH v.operator
        WHERE t.status = com.example.busbooking.enums.TripStatus.SCHEDULED
          AND t.departureTime > :now
          AND (:originId is null OR r.origin.id = :originId)
          AND (:destinationId is null OR r.destination.id = :destinationId)
          AND (cast(:start as LocalDateTime) is null OR (t.departureTime >= :start AND t.departureTime < :end))
        ORDER BY t.departureTime ASC, t.id ASC
        """, countQuery = """
        SELECT count(t) FROM TripEntity t
        JOIN t.route r
        WHERE t.status = com.example.busbooking.enums.TripStatus.SCHEDULED
          AND t.departureTime > :now
          AND (:originId is null OR r.origin.id = :originId)
          AND (:destinationId is null OR r.destination.id = :destinationId)
          AND (cast(:start as LocalDateTime) is null OR (t.departureTime >= :start AND t.departureTime < :end))
        """)
    Page<TripEntity> search(Long originId, Long destinationId, LocalDateTime start, LocalDateTime end,
                            LocalDateTime now, Pageable pageable);

    @Query("""
        SELECT t
        FROM TripEntity t
        JOIN FETCH t.route r
        JOIN FETCH r.origin
        JOIN FETCH r.destination
        JOIN FETCH t.vehicle v
        JOIN FETCH v.operator
        WHERE t.id = :tripId
        """)
    Optional<TripEntity> findDetailedById(@Param("tripId") Long tripId);

    // Lock the root row before loading associations. A joined locking query can lose the row
    // during PostgreSQL's recheck if a concurrent update changes its vehicle foreign key.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TripEntity t WHERE t.id = :tripId")
    Optional<TripEntity> findByIdForUpdate(@Param("tripId") Long tripId);
}
