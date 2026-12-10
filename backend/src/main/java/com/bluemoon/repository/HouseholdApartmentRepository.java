package com.bluemoon.repository;

import com.bluemoon.entity.HouseholdApartment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface HouseholdApartmentRepository extends JpaRepository<HouseholdApartment, Long> {

    @Query("SELECT ha FROM HouseholdApartment ha WHERE ha.apartment.apartmentId = :apartmentId AND ha.endDate IS NULL")
    Optional<HouseholdApartment> findActiveByApartmentId(@Param("apartmentId") Long apartmentId);

    @Query("SELECT ha FROM HouseholdApartment ha WHERE ha.household.householdId = :householdId AND ha.endDate IS NULL")
    Optional<HouseholdApartment> findActiveByHouseholdId(@Param("householdId") Long householdId);

    /** Có lịch sử cư trú nào của căn hộ kéo dài quá ngày startDate không (trùng khoảng thời gian). */
    @Query("""
            SELECT COUNT(ha) > 0 FROM HouseholdApartment ha
            WHERE ha.apartment.apartmentId = :apartmentId
              AND (ha.endDate IS NULL OR ha.endDate > :startDate)
            """)
    boolean existsOverlapForApartment(@Param("apartmentId") Long apartmentId,
                                      @Param("startDate") LocalDate startDate);

    /** Các hộ có thời gian ở căn hộ giao với khoảng [periodStart, periodEnd], hộ mới nhất trước. */
    @Query("""
            SELECT ha.household.householdId FROM HouseholdApartment ha
            WHERE ha.apartment.apartmentId = :apartmentId
              AND ha.startDate <= :periodEnd
              AND (ha.endDate IS NULL OR ha.endDate >= :periodStart)
            ORDER BY ha.startDate DESC, ha.assignmentId DESC
            """)
    List<Long> findHouseholdIdsInPeriod(@Param("apartmentId") Long apartmentId,
                                        @Param("periodStart") LocalDate periodStart,
                                        @Param("periodEnd") LocalDate periodEnd);

    List<HouseholdApartment> findByHousehold_HouseholdIdOrderByStartDateDescAssignmentIdDesc(Long householdId);

    @EntityGraph(attributePaths = "household")
    List<HouseholdApartment> findByApartment_ApartmentIdOrderByStartDateDescAssignmentIdDesc(Long apartmentId);
}
