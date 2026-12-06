package com.bluemoon.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class PaymentResponse {
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long obligationId;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long donationCampaignId;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long paymentRequestId;
    private String campaignTitle;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long apartmentId;
    private String apartmentNumber;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long payerPersonId;
    private BigDecimal amount;
    private String paymentMethod;
    private String paymentStatus;
    private String paymentSource;
    private LocalDateTime paidAt;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long recordedByAccountId;
    private String reversalReason;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long reversedByAccountId;
    private LocalDateTime reversedAt;
}
