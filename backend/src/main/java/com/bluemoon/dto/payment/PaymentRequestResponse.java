package com.bluemoon.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class PaymentRequestResponse {
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long obligationId;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long donationCampaignId;
    private String campaignTitle;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long apartmentId;
    private String apartmentNumber;
    private BigDecimal amount;
    private String paymentReference;
    private String status;
    private LocalDateTime expiresAt;
    private String qrCodeUrl;
    /** true khi chạy mock mode: QR chỉ để minh họa, không có tài khoản nhận tiền. */
    private boolean demo;
    private String demoNotice;
    private String bankId;
    private String accountNumber;
    private String accountName;
    private LocalDateTime createdAt;

    /** Contract API gọi khóa này là paymentRequestId. */
    @com.fasterxml.jackson.annotation.JsonProperty("paymentRequestId")
    public String paymentRequestId() {
        return id == null ? null : id.toString();
    }
}
