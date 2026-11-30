package com.bluemoon.repository;

import com.bluemoon.entity.ResidenceChange;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ResidenceChangeRepository extends JpaRepository<ResidenceChange, Long> {

    /** keyword rỗng khớp mọi bản ghi (họ tên và mã căn hộ đều NOT NULL). */
    @EntityGraph(attributePaths = {"person", "apartment"})
    @Query("""
            SELECT rc FROM ResidenceChange rc
            WHERE (:changeType IS NULL OR rc.changeType = :changeType)
              AND (:personId IS NULL OR rc.person.personId = :personId)
              AND (:apartmentId IS NULL OR rc.apartment.apartmentId = :apartmentId)
              AND (LOWER(rc.person.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(rc.apartment.apartmentNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<ResidenceChange> search(@Param("changeType") ResidenceChange.ChangeType changeType,
                                 @Param("personId") Long personId,
                                 @Param("apartmentId") Long apartmentId,
                                 @Param("keyword") String keyword,
                                 Pageable pageable);

    /**
     * Có bản ghi cùng loại của người này trùng khoảng [from, to) không; to = null là chưa có ngày kết thúc.
     * Hai bản ghi cùng ngày bắt đầu cũng tính là trùng.
     */
    @Query("""
            SELECT COUNT(rc) > 0 FROM ResidenceChange rc
            WHERE rc.person.personId = :personId
              AND rc.changeType = :changeType
              AND (rc.effectiveFrom = :from
                   OR ((rc.effectiveTo IS NULL OR rc.effectiveTo > :from)
                       AND (:to IS NULL OR rc.effectiveFrom < :to)))
            """)
    boolean existsOverlap(@Param("personId") Long personId,
                          @Param("changeType") ResidenceChange.ChangeType changeType,
                          @Param("from") LocalDate from,
                          @Param("to") LocalDate to);

    /** Căn hộ còn người tạm trú sau ngày date không (chưa có ngày kết thúc, hoặc kết thúc sau date). */
    @Query("""
            SELECT COUNT(rc) > 0 FROM ResidenceChange rc
            WHERE rc.apartment.apartmentId = :apartmentId
              AND rc.changeType = com.bluemoon.entity.ResidenceChange.ChangeType.TEMPORARY_RESIDENCE
              AND (rc.effectiveTo IS NULL OR rc.effectiveTo > :date)
            """)
    boolean existsTemporaryResident(@Param("apartmentId") Long apartmentId, @Param("date") LocalDate date);

    /** Khóa các dòng để không ghi đè ngày kết thúc vừa được lưu bởi yêu cầu khác. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ResidenceChange> findByPerson_PersonIdAndApartment_ApartmentIdAndChangeType(
            Long personId, Long apartmentId, ResidenceChange.ChangeType changeType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rc FROM ResidenceChange rc WHERE rc.residenceChangeId = :id")
    Optional<ResidenceChange> findByIdForUpdate(@Param("id") Long id);
}
