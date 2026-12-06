package com.bluemoon.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class BankTransactionResponse {
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;
    private String externalTransactionId;
    private String gateway;
    private String accountNumber;
    private BigDecimal amount;
    private String direction;
    private String content;
    private LocalDateTime transactionDate;
    private String processingStatus;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long paymentId;
    private String notes;
    private LocalDateTime createdAt;
}
