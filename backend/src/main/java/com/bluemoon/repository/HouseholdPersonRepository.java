package com.bluemoon.repository;

import com.bluemoon.entity.HouseholdPerson;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface HouseholdPersonRepository extends JpaRepository<HouseholdPerson, Long> {
    List<HouseholdPerson> findByHousehold_HouseholdId(Long householdId);
    List<HouseholdPerson> findByPerson_PersonId(Long personId);

    /** Quan hệ hộ đang hiệu lực của một người (schema đảm bảo tối đa một). */
    Optional<HouseholdPerson> findByPerson_PersonIdAndEndDateIsNull(Long personId);

    Page<HouseholdPerson> findByHousehold_HouseholdIdAndEndDateIsNull(Long householdId, Pageable pageable);

    long countByHousehold_HouseholdIdAndEndDateIsNull(Long householdId);

    boolean existsByHousehold_HouseholdIdAndPerson_PersonIdAndStartDate(Long householdId, Long personId,
                                                                        LocalDate startDate);

    @Query("""
            SELECT COUNT(hp) > 0 FROM HouseholdPerson hp
            WHERE hp.person.personId = :personId
              AND (hp.endDate IS NULL OR hp.endDate > :startDate)
            """)
    boolean existsOverlapForPerson(@Param("personId") Long personId, @Param("startDate") LocalDate startDate);

    List<HouseholdPerson> findByHousehold_HouseholdIdAndEndDateIsNull(Long householdId);

    Optional<HouseholdPerson> findByHousehold_HouseholdIdAndPerson_PersonIdAndEndDateIsNull(Long householdId,
                                                                                            Long personId);

    List<HouseholdPerson> findByHousehold_HouseholdIdOrderByStartDateDescHouseholdPersonIdDesc(Long householdId);
}
