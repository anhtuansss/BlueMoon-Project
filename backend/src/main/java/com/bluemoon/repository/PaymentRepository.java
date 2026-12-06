package com.bluemoon.repository;

import com.bluemoon.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByObligationId(Long obligationId);
    List<Payment> findByApartmentId(Long apartmentId);
    Optional<Payment> findFirstByObligationIdAndPaymentStatus(Long obligationId, Payment.PaymentStatus paymentStatus);

    List<Payment> findByObligationIdOrderByPaidAtDesc(Long obligationId);
    List<Payment> findByDonationCampaignIdOrderByPaidAtDesc(Long donationCampaignId);
    List<Payment> findByApartmentIdOrderByPaidAtDesc(Long apartmentId);
    List<Payment> findAllByOrderByPaidAtDesc();
}
