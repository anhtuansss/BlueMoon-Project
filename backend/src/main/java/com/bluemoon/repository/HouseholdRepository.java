package com.bluemoon.repository;

import com.bluemoon.entity.Household;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HouseholdRepository extends JpaRepository<Household, Long> {
    List<Household> findByIsActiveTrue();

    @Query("""
            SELECT h FROM Household h
            WHERE LOWER(h.householdName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR h.contactPhone LIKE CONCAT('%', :keyword, '%')
            """)
    Page<Household> search(@Param("keyword") String keyword, Pageable pageable);
}
