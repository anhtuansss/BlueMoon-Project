package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.fee.FeeCampaignPreviewResponse;
import com.bluemoon.dto.fee.FeeObligationPreviewItemDto;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.FeeCampaignService;
import com.bluemoon.service.FeeObligationQueryService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FeeCampaignController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class, TokenBlacklistService.class, GlobalExceptionHandler.class})
class FeeCampaignPreviewControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private FeeCampaignService feeCampaignService;

    @MockitoBean
    private FeeObligationQueryService feeObligationQueryService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    private String tokenFor(Long id, String role) {
        return jwtTokenProvider.generateToken(new UserPrincipal(id, id, role.toLowerCase(), "", role));
    }

    @Test
    void previewEndpointSerializesStringApartmentIdIgnoresClientAreaAndEnforcesRbac() throws Exception {
        FeeObligationPreviewItemDto item = new FeeObligationPreviewItemDto(
                101L,
                "A-101",
                new BigDecimal("70.50"),
                new BigDecimal("7000.00"),
                new BigDecimal("493500")
        );
        FeeCampaignPreviewResponse mockRes = new FeeCampaignPreviewResponse(
                new BigDecimal("7000.00"),
                1,
                new BigDecimal("493500"),
                List.of(item),
                0,
                25,
                1L,
                1
        );

        when(feeCampaignService.previewCampaign(any(), any(), eq(0), eq(25))).thenReturn(mockRes);

        String payloadWithInjectedArea = """
                {
                  "feeTypeId": "2",
                  "campaignName": "Phí quản lý tháng 11/2026",
                  "feePeriod": "2026-11",
                  "collectionStartDate": "2026-11-01",
                  "dueDate": "2026-11-30",
                  "area": 1.00,
                  "target": { "mode": "ONE_APARTMENT", "apartmentId": "101", "area": 1.00 }
                }
                """;

        mockMvc.perform(post("/api/v1/fee-campaigns/preview?page=0&size=25")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadWithInjectedArea))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.apartmentCount", is(1)))
                .andExpect(jsonPath("$.data.totalAmount", is(493500)))
                .andExpect(jsonPath("$.data.page", is(0)))
                .andExpect(jsonPath("$.data.size", is(25)))
                .andExpect(jsonPath("$.data.totalElements", is(1)))
                .andExpect(jsonPath("$.data.totalPages", is(1)))
                .andExpect(jsonPath("$.data.items[0].apartmentId", is("101")))
                .andExpect(jsonPath("$.data.items[0].apartmentNumber", is("A-101")))
                .andExpect(jsonPath("$.data.items[0].amountDue", is(493500)));

        // Cư dân (RESIDENT) không được phép gọi API preview tạo khoản thu
        mockMvc.perform(post("/api/v1/fee-campaigns/preview")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadWithInjectedArea))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));
    }

    @Test
    void previewEndpointRejectsInvalidFeePeriodFormat() throws Exception {
        String invalidPeriodPayload = """
                {
                  "feeTypeId": "2",
                  "campaignName": "Phí quản lý",
                  "feePeriod": "11/2026",
                  "collectionStartDate": "2026-11-01",
                  "dueDate": "2026-11-30",
                  "target": { "mode": "ALL_ACTIVE" }
                }
                """;

        mockMvc.perform(post("/api/v1/fee-campaigns/preview")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPeriodPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code", is("VALIDATION_FAILED")));
    }
}
