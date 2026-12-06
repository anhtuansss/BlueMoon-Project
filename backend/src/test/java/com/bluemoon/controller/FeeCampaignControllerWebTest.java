package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.fee.FeeCampaignResponse;
import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.exception.AppException;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FeeCampaignController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class, TokenBlacklistService.class, GlobalExceptionHandler.class})
class FeeCampaignControllerWebTest {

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
    void createAndCancelEndpointsEnforceRbacAndReturnStringIds() throws Exception {
        FeeCampaignResponse created = new FeeCampaignResponse();
        created.setId(10L);
        created.setFeeTypeId(2L);
        created.setFeeTypeName("Phí quản lý");
        created.setTitle("Phí quản lý tháng 11/2026");
        created.setCyclePeriod("2026-11");
        created.setAppliedUnitPrice(new BigDecimal("7000.00"));
        created.setStartDate(LocalDate.of(2026, 11, 1));
        created.setDueDate(LocalDate.of(2026, 11, 30));
        created.setStatus("ACTIVE");
        created.setTotalApartments(2);
        created.setTotalAmount(new BigDecimal("880250"));
        created.setCreatedByAccountId(2L);

        when(feeCampaignService.createCampaign(any(), any(UserPrincipal.class))).thenReturn(created);

        String createBody = """
                {
                  "feeTypeId": "2",
                  "campaignName": "Phí quản lý tháng 11/2026",
                  "feePeriod": "2026-11",
                  "collectionStartDate": "2026-11-01",
                  "dueDate": "2026-11-30",
                  "target": { "mode": "ALL_ACTIVE" }
                }
                """;

        mockMvc.perform(post("/api/v1/fee-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id", is("10")))
                .andExpect(jsonPath("$.data.feeTypeId", is("2")))
                .andExpect(jsonPath("$.data.status", is("ACTIVE")))
                .andExpect(jsonPath("$.data.totalAmount", is(880250)));

        // Trùng đợt thu -> 409 DUPLICATE_FEE_CAMPAIGN
        when(feeCampaignService.createCampaign(any(), any(UserPrincipal.class)))
                .thenThrow(new AppException("DUPLICATE_FEE_CAMPAIGN", "Đã tồn tại", HttpStatus.CONFLICT));

        mockMvc.perform(post("/api/v1/fee-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code", is("DUPLICATE_FEE_CAMPAIGN")));

        // Hủy đợt thu: NV bị chặn 403 FORBIDDEN, chỉ BQT được phép gọi
        mockMvc.perform(post("/api/v1/fee-campaigns/10/cancel")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        created.setStatus("CANCELLED");
        when(feeCampaignService.cancelCampaign(eq(10L), eq(1L))).thenReturn(created);

        mockMvc.perform(post("/api/v1/fee-campaigns/10/cancel")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("CANCELLED")));
    }

    @Test
    void patchAndPaginatedObligationEndpointsWorkCorrectly() throws Exception {
        FeeCampaignResponse updated = new FeeCampaignResponse();
        updated.setId(10L);
        updated.setFeeTypeId(2L);
        updated.setTitle("Tên cập nhật");
        updated.setStatus("ACTIVE");
        when(feeCampaignService.updateCampaign(eq(10L), any())).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/fee-campaigns/10")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campaignName\": \"Tên cập nhật\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is("10")))
                .andExpect(jsonPath("$.data.campaignName", is("Tên cập nhật")));

        FeeObligationDto obDto = new FeeObligationDto();
        obDto.setId(100L);
        obDto.setCampaignId(10L);
        obDto.setApartmentId(101L);
        obDto.setApartmentNumber("A-101");
        obDto.setFeeTypeId(2L);
        obDto.setAmountDue(new BigDecimal("493500"));
        obDto.setPaymentStatus("UNPAID");

        when(feeObligationQueryService.getObligationsPageForViewer(any(), any(), any(), any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(obDto), 0, 20, 1L, 1));
        when(feeObligationQueryService.getObligationById(any(), eq(100L))).thenReturn(obDto);

        mockMvc.perform(get("/api/v1/fee-obligations")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id", is("100")))
                .andExpect(jsonPath("$.data.items[0].apartmentId", is("101")))
                .andExpect(jsonPath("$.data.totalElements", is(1)));

        mockMvc.perform(get("/api/v1/fee-obligations/100")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is("100")))
                .andExpect(jsonPath("$.data.amountDue", is(493500)));
    }
}
