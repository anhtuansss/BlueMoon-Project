package com.bluemoon.repository;

import com.bluemoon.entity.Apartment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApartmentRepository extends JpaRepository<Apartment, Long> {
    Optional<Apartment> findByApartmentNumber(String apartmentNumber);
    boolean existsByApartmentNumber(String apartmentNumber);
    List<Apartment> findByIsActiveTrue();

    /** keyword rỗng khớp mọi căn hộ; isActive và apartmentId null nghĩa là không lọc. */
    @Query("""
            SELECT a FROM Apartment a
            WHERE (:isActive IS NULL OR a.isActive = :isActive)
              AND (:apartmentId IS NULL OR a.apartmentId = :apartmentId)
              AND LOWER(a.apartmentNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
            """)
    Page<Apartment> search(@Param("isActive") Boolean isActive,
                           @Param("keyword") String keyword,
                           @Param("apartmentId") Long apartmentId,
                           Pageable pageable);

    /** Khóa dòng căn hộ để việc gán hộ và ngừng sử dụng không chạy chồng nhau. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Apartment a WHERE a.apartmentId = :apartmentId")
    Optional<Apartment> findByIdForUpdate(@Param("apartmentId") Long apartmentId);
}
