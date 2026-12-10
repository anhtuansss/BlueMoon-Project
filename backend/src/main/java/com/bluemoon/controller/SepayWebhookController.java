package com.bluemoon.controller;

import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * F06 — nhận webhook SePay. SecurityConfig cho phép đường dẫn này không cần JWT,
 * nên controller tự xác thực bằng API key (header "Authorization: Apikey <key>").
 * Webhook bị từ chối khi chưa cấu hình sepay.api.key.
 */
@RestController
@RequestMapping("/api/v1/integrations/sepay")
public class SepayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(SepayWebhookController.class);

    private final PaymentService paymentService;

    @Value("${sepay.api.key:}")
    private String apiKey;

    public SepayWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> handleWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody SepayWebhookPayload payload) {
        if (!isAuthorized(authorization)) {
            log.warn("Webhook SePay bị từ chối: thiếu hoặc sai API key");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success", false, "message", "Unauthorized"));
        }
        paymentService.processWebhook(payload);
        return ResponseEntity.ok(Map.of("success", true));
    }


    private boolean isAuthorized(String authorization) {
        if (apiKey == null || apiKey.isBlank() || authorization == null) {
            return false;
        }
        byte[] expected = ("Apikey " + apiKey).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, authorization.trim().getBytes(StandardCharsets.UTF_8));
    }
}
