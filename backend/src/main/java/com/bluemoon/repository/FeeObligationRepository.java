package com.bluemoon.repository;

import com.bluemoon.entity.FeeObligation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface FeeObligationRepository extends JpaRepository<FeeObligation, Long> {
    List<FeeObligation> findByCampaignId(Long campaignId);
    List<FeeObligation> findByCampaignIdIn(Collection<Long> campaignIds);
    List<FeeObligation> findByApartmentId(Long apartmentId);
    /** Công nợ thuộc hộ gia đình: hộ mới vào cùng căn hộ không thấy nợ của hộ cũ. */
    List<FeeObligation> findByHouseholdId(Long householdId);
    Optional<FeeObligation> findByCampaignIdAndHouseholdId(Long campaignId, Long householdId);
    Optional<FeeObligation> findByCampaignIdAndApartmentId(Long campaignId, Long apartmentId);
    List<FeeObligation> findByPaymentStatus(FeeObligation.PaymentStatus paymentStatus);
}
