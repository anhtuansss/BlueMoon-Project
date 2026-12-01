package com.bluemoon.repository;

import com.bluemoon.entity.FeeObligationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FeeObligationHistoryRepository extends JpaRepository<FeeObligationHistory, Long> {
    List<FeeObligationHistory> findByObligationIdOrderByChangedAtDesc(Long obligationId);
}
