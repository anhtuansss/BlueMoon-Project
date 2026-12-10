package com.bluemoon.controller;

import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Kiểm tra xác thực webhook SePay: key rỗng/sai bị từ chối. Dùng key giả chỉ cho test. */
class SepayWebhookControllerTest {

    private final PaymentService paymentService = mock(PaymentService.class);
    private SepayWebhookController controller;

    @BeforeEach
    void setUp() {
        controller = new SepayWebhookController(paymentService);
        ReflectionTestUtils.setField(controller, "apiKey", "test-key");
    }

    @Test
    void rejectsMissingWrongOrUnconfiguredKey() {
        SepayWebhookPayload payload = new SepayWebhookPayload();

        assertEquals(HttpStatus.UNAUTHORIZED, controller.handleWebhook(null, payload).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, controller.handleWebhook("Apikey wrong", payload).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, controller.handleWebhook("Bearer test-key", payload).getStatusCode());

        ReflectionTestUtils.setField(controller, "apiKey", "");
        assertEquals(HttpStatus.UNAUTHORIZED, controller.handleWebhook("Apikey ", payload).getStatusCode(),
                "Chưa cấu hình key thì không được chấp nhận webhook");
        verify(paymentService, never()).processWebhook(any());
    }

    @Test
    void acceptsCorrectKey() {
        SepayWebhookPayload payload = new SepayWebhookPayload();

        ResponseEntity<Map<String, Object>> response = controller.handleWebhook("Apikey test-key", payload);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(paymentService).processWebhook(payload);
    }

}
