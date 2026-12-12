package com.example.busbooking.repository;

import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    @Override
    @EntityGraph(attributePaths = "role")
    Optional<UserEntity> findById(Long id);

    @EntityGraph(attributePaths = "role")
    @Query("select u from UserEntity u where u.email = lower(trim(:email))")
    Optional<UserEntity> findByEmail(String email);

    @Query("select (count(u) > 0) from UserEntity u where u.email = lower(trim(:email))")
    boolean existsByEmail(String email);

    @EntityGraph(attributePaths = "role")
    Optional<UserEntity> findByRoleName(RoleName name);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserEntity u set u.fullName = :name, u.phone = :phone "
            + "where u.id = :id and u.status = :status and u.emailVerified = true")
    int updateProfile(@Param("id") Long id, @Param("name") String fullName,
                      @Param("phone") String phone, @Param("status") UserStatus status);
}
