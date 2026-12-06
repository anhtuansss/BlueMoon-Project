package com.bluemoon.controller;

import com.bluemoon.dto.payment.MockSepayWebhookRequest;
import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.exception.AppException;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.PaymentService;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * F06 — nhận webhook SePay. SecurityConfig cho phép đường dẫn này không cần JWT,
 * nên controller tự xác thực bằng API key (header "Authorization: Apikey <key>").
 * Webhook bị từ chối khi chưa cấu hình sepay.api.key; mock-webhook mặc định tắt.
 */
@RestController
@RequestMapping("/api/v1/integrations/sepay")
public class SepayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(SepayWebhookController.class);

    private final PaymentService paymentService;

    @Value("${sepay.api.key:}")
    private String apiKey;

    @Value("${sepay.mock-webhook.enabled:false}")
    private boolean mockEnabled;

    @Value("${spring.profiles.active:}")
    private String activeProfiles;

    /** Mock webhook xác nhận tiền không cần ngân hàng, tuyệt đối không được mở ở production. */
    @PostConstruct
    void refuseMockInProduction() {
        if (mockEnabled && activeProfiles != null && java.util.Arrays.asList(activeProfiles.split("[,\s]+")).contains("prod")) {
            throw new IllegalStateException("sepay.mock-webhook.enabled=true không được dùng với profile prod");
        }
    }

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

    // SecurityConfig (F01) cho phép cả đường dẫn này không cần JWT, nên tự yêu cầu đăng nhập BQT/NV tại đây:
    // chưa đăng nhập = 401, sai vai trò = 403 (@PreAuthorize sẽ trả 403 cho cả người chưa đăng nhập).
    @PostMapping("/mock-webhook")
    public ResponseEntity<ApiResponse<String>> handleMockWebhook(@Valid @RequestBody MockSepayWebhookRequest request,
                                                                 @AuthenticationPrincipal UserPrincipal user) {
        if (!mockEnabled) {
            throw new AppException("NOT_FOUND", "Không tìm thấy", HttpStatus.NOT_FOUND);
        }
        if (user == null) {
            throw new AppException("UNAUTHORIZED", "Chưa đăng nhập hoặc token không hợp lệ", HttpStatus.UNAUTHORIZED);
        }
        if (!"BQT".equals(user.getRole()) && !"NV".equals(user.getRole())) {
            throw new AppException("FORBIDDEN", "Bạn không có quyền thực hiện chức năng này", HttpStatus.FORBIDDEN);
        }
        paymentService.processMockWebhook(request);
        return ResponseEntity.ok(ApiResponse.success("Mock webhook đã được xử lý"));
    }

    private boolean isAuthorized(String authorization) {
        if (apiKey == null || apiKey.isBlank() || authorization == null) {
            return false;
        }
        byte[] expected = ("Apikey " + apiKey).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, authorization.trim().getBytes(StandardCharsets.UTF_8));
    }
}
