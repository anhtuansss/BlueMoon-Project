package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.DonationCampaignService;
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

@WebMvcTest(DonationCampaignController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class, TokenBlacklistService.class, GlobalExceptionHandler.class})
class DonationCampaignControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private DonationCampaignService donationCampaignService;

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
    void createActivateCloseCancelAndListEndpointsEnforceRbacAndStringIdSerialization() throws Exception {
        DonationCampaignResponse res = new DonationCampaignResponse();
        res.setId(5L);
        res.setCampaignName("Quỹ Tết thiếu nhi");
        res.setStartDate(LocalDate.of(2026, 12, 1));
        res.setEndDate(LocalDate.of(2026, 12, 25));
        res.setTargetAmount(new BigDecimal("15000000"));
        res.setStatus("DRAFT");
        res.setCreatedByAccountId(2L);

        when(donationCampaignService.createCampaign(any(), eq(2L))).thenReturn(res);

        String body = """
                {
                  "campaignName": "Quỹ Tết thiếu nhi",
                  "description": "Đóng góp tự nguyện cho các cháu nhỏ",
                  "startDate": "2026-12-01",
                  "endDate": "2026-12-25",
                  "targetAmount": 15000000
                }
                """;

        // NV tạo chiến dịch đóng góp -> 201 Created, ID trả dạng String
        mockMvc.perform(post("/api/v1/donation-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id", is("5")))
                .andExpect(jsonPath("$.data.createdByAccountId", is("2")))
                .andExpect(jsonPath("$.data.status", is("DRAFT")))
                .andExpect(jsonPath("$.data.targetAmount", is(15000000)));

        // Cư dân (RESIDENT) không có quyền tạo hoặc kích hoạt đợt đóng góp -> 403 FORBIDDEN
        mockMvc.perform(post("/api/v1/donation-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        mockMvc.perform(post("/api/v1/donation-campaigns/5/activate")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT")))
                .andExpect(status().isForbidden());

        // Kích hoạt -> ACTIVE
        res.setStatus("ACTIVE");
        when(donationCampaignService.activateCampaign(5L)).thenReturn(res);

        mockMvc.perform(post("/api/v1/donation-campaigns/5/activate")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is("5")))
                .andExpect(jsonPath("$.data.status", is("ACTIVE")));

        // Cư dân được phép xem danh sách đợt đóng góp
        when(donationCampaignService.getCampaignsPage(any(), any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(res), 0, 20, 1L, 1));

        mockMvc.perform(get("/api/v1/donation-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id", is("5")))
                .andExpect(jsonPath("$.data.items[0].status", is("ACTIVE")));

        // Chỉ BQT được hủy đợt đóng góp (SRS UC004 3b/3c)
        mockMvc.perform(post("/api/v1/donation-campaigns/5/cancel")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV")))
                .andExpect(status().isForbidden());

        // Sửa & Đóng chiến dịch
        when(donationCampaignService.updateCampaign(eq(5L), any())).thenReturn(res);
        mockMvc.perform(patch("/api/v1/donation-campaigns/5")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"Cập nhật mô tả\"}"))
                .andExpect(status().isOk());

        res.setStatus("CLOSED");
        when(donationCampaignService.closeCampaign(5L)).thenReturn(res);
        mockMvc.perform(post("/api/v1/donation-campaigns/5/close")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("CLOSED")));
    }

    @Test
    void rejectsMissingRequiredFieldsOrNegativeTargetAmount() throws Exception {
        mockMvc.perform(post("/api/v1/donation-campaigns")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campaignName\": \"\", \"startDate\": \"2026-12-01\", \"endDate\": \"2026-12-20\", \"targetAmount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code", is("VALIDATION_FAILED")));
    }
}
