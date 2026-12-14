package com.example.busbooking.repository;

import com.example.busbooking.entity.BookingEntity;
import com.example.busbooking.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<BookingEntity, Long> {
    @Query("""
        SELECT COALESCE(SUM(b.quantity), 0) FROM BookingEntity b
        WHERE b.tripId = :tripId AND b.status = com.example.busbooking.enums.BookingStatus.CONFIRMED
        """)
    long countConfirmedSeats(@Param("tripId") Long tripId);

    @Query(value = """
        SELECT b FROM BookingEntity b
        WHERE (:userId is null OR b.userId = :userId)
          AND (:tripId is null OR b.tripId = :tripId)
          AND (:status is null OR b.status = :status)
        ORDER BY b.bookedAt DESC, b.id DESC
        """, countQuery = """
        SELECT count(b) FROM BookingEntity b
        WHERE (:userId is null OR b.userId = :userId)
          AND (:tripId is null OR b.tripId = :tripId)
          AND (:status is null OR b.status = :status)
        """)
    Page<BookingEntity> findForAdmin(Long userId, Long tripId, BookingStatus status, Pageable pageable);

    Page<BookingEntity> findAllByUserIdOrderByBookedAtDescIdDesc(Long userId, Pageable pageable);

    Optional<BookingEntity> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingEntity b WHERE b.id = :id")
    Optional<BookingEntity> findByIdForUpdate(@Param("id") Long id);
}
