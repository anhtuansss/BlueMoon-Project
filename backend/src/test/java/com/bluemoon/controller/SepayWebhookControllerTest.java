package com.bluemoon.controller;

import com.bluemoon.dto.payment.MockSepayWebhookRequest;
import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.exception.AppException;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Kiểm tra xác thực webhook SePay: key rỗng/sai bị từ chối, mock mặc định tắt. Dùng key giả chỉ cho test. */
class SepayWebhookControllerTest {

    private final PaymentService paymentService = mock(PaymentService.class);
    private SepayWebhookController controller;
    private final UserPrincipal staff = new UserPrincipal(2L, 2L, "nv", "", "NV");

    @BeforeEach
    void setUp() {
        controller = new SepayWebhookController(paymentService);
        ReflectionTestUtils.setField(controller, "apiKey", "test-key");
        ReflectionTestUtils.setField(controller, "mockEnabled", false);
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

    @Test
    void mockWebhookCannotStartWithProdProfile() {
        ReflectionTestUtils.setField(controller, "mockEnabled", true);
        ReflectionTestUtils.setField(controller, "activeProfiles", "prod");
        assertThrows(IllegalStateException.class, () -> controller.refuseMockInProduction());

        ReflectionTestUtils.setField(controller, "activeProfiles", "dev");
        assertDoesNotThrow(() -> controller.refuseMockInProduction());
        ReflectionTestUtils.setField(controller, "mockEnabled", false);
        ReflectionTestUtils.setField(controller, "activeProfiles", "prod");
        assertDoesNotThrow(() -> controller.refuseMockInProduction());
    }

    @Test
    void mockWebhookIsDisabledByDefault() {
        MockSepayWebhookRequest request = new MockSepayWebhookRequest();
        request.setTransactionId("T1");
        request.setAmount(new BigDecimal("1000"));
        request.setContent("x");

        AppException e = assertThrows(AppException.class, () -> controller.handleMockWebhook(request, staff));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        verify(paymentService, never()).processMockWebhook(any());

        ReflectionTestUtils.setField(controller, "mockEnabled", true);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(AppException.class,
                () -> controller.handleMockWebhook(request, null)).getStatus(), "chưa đăng nhập phải là 401");
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(AppException.class,
                () -> controller.handleMockWebhook(request, new UserPrincipal(9L, 9L, "cd", "", "RESIDENT"))).getStatus());
        verify(paymentService, never()).processMockWebhook(any());
        assertEquals(HttpStatus.OK, controller.handleMockWebhook(request, staff).getStatusCode());
        verify(paymentService).processMockWebhook(request);
    }
}
