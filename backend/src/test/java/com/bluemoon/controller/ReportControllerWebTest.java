package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.report.*;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.exception.AppException;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ReportService;
import com.bluemoon.service.report.FeeReportExporter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReportController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenProvider.class,
        TokenBlacklistService.class,
        GlobalExceptionHandler.class,
        FeeReportExporter.class
})
class ReportControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private ReportService reportService;

    private MockMvc mockMvc;
    private String bqtToken;
    private String nvToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        this.bqtToken = tokenFor(1L, "BQT");
        this.nvToken = tokenFor(2L, "NV");
        this.residentToken = tokenFor(3L, "RESIDENT");
    }

    private String tokenFor(Long id, String role) {
        return jwtTokenProvider.generateToken(new UserPrincipal(id, id, role.toLowerCase(), "", role));
    }

    @Test
    void unauthenticatedRequestsToReportsAndMeEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/reports/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reports/mandatory-fees/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/financial-summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void feeExportIsOnlyForBqtAndNvAndReturnsNonEmptyFileWithAsciiFilename() throws Exception {
        when(reportService.getFeeReportExportData(any(), eq("2026-10"), eq(1L), eq("ACTIVE")))
                .thenReturn(new FeeReportExportData(List.of(
                        new FeeReportExportData.Row("Hộ Nguyễn Văn An", "A-101", "Phí quản lý", "2026-10",
                                new BigDecimal("420000"), "OVERDUE", null)),
                        new BigDecimal("420000"), BigDecimal.ZERO, new BigDecimal("420000")));
        String today = LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String query = "&feePeriod=2026-10&feeTypeId=1&campaignStatus=ACTIVE";

        mockMvc.perform(get("/api/v1/reports/fees/export?format=xlsx" + query).header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"bao-cao-thu-phi-" + today + ".xlsx\""))
                .andExpect(result -> assertTrue(result.getResponse().getContentAsByteArray().length > 0));

        mockMvc.perform(get("/api/v1/reports/fees/export?format=pdf" + query).header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"bao-cao-thu-phi-" + today + ".pdf\""))
                .andExpect(result -> assertTrue(result.getResponse().getContentAsByteArray().length > 0));

        mockMvc.perform(get("/api/v1/reports/fees/export?format=pdf").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports/fees/export?format=csv").header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bqtAndNvCanAccessAllBuildingReportsWithStringIdsButCannotAccessResidentMeEndpoints() throws Exception {
        DashboardReportResponse dash = new DashboardReportResponse(
                10, 9, 1, 30, 2, 1,
                new DashboardKpiSummaryDto(new BigDecimal("1000000"), new BigDecimal("600000"),
                        new BigDecimal("400000"), new BigDecimal("60.00"), 6, 3, 1, 0),
                new BigDecimal("250000"), 3,
                List.of(new PeriodFeeBreakdownDto("2026-11", 1, new BigDecimal("1000000"),
                        new BigDecimal("600000"), new BigDecimal("400000"), new BigDecimal("60.00"))),
                List.of(new CampaignFeeBreakdownDto(15L, "Phí quản lý T11", 2L, "Phí quản lý",
                        "2026-11", LocalDate.of(2026, 11, 30), "ACTIVE",
                        new BigDecimal("1000000"), new BigDecimal("600000"), new BigDecimal("400000"),
                        new BigDecimal("60.00"), 6, 3, 1))
        );
        when(reportService.getDashboardReport(any(), any())).thenReturn(dash);
        when(reportService.getMandatoryFeeSummary(any(), any(), any(), any(), any(), any()))
                .thenReturn(new MandatoryFeeSummaryReportResponse(
                        new BigDecimal("1000000"), new BigDecimal("600000"), new BigDecimal("400000"),
                        new BigDecimal("60.00"), 6, 3, 1, 0, List.of(), List.of(),
                        List.of(new ApartmentFeeBreakdownDto(101L, "A-101",
                                new BigDecimal("500000"), new BigDecimal("500000"), BigDecimal.ZERO, 1, 0, 0))
                ));
        when(reportService.getMandatoryFeeObligations(any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(
                        new FeeObligationReportItemDto(99L, 15L, "Phí quản lý T11", 2L, "Phí quản lý",
                                "2026-11", 101L, "A-101", new BigDecimal("60.00"), new BigDecimal("7000.00"),
                                new BigDecimal("420000"), new BigDecimal("420000"), BigDecimal.ZERO,
                                LocalDate.of(2026, 11, 30), "PAID", LocalDateTime.now(), LocalDateTime.now())
                ), 0, 20, 1, 1));
        when(reportService.getPaymentsReport(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(reportService.getDonationSummary(any(), any(), any()))
                .thenReturn(new DonationSummaryReportResponse(1, new BigDecimal("5000000"), new BigDecimal("500000"), 2,
                        List.of(new DonationCampaignReportItemDto(7L, "Quỹ khuyến học", "ACTIVE",
                                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                                new BigDecimal("5000000"), new BigDecimal("500000"), 2, new BigDecimal("10.00")))));
        when(reportService.getDonationCampaignPayments(any(), eq(7L), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        for (String staffToken : List.of(bqtToken, nvToken)) {
            mockMvc.perform(get("/api/v1/reports/dashboard").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.recentCampaigns[0].campaignId", is("15")))
                    .andExpect(jsonPath("$.data.recentCampaigns[0].feeTypeId", is("2")));

            mockMvc.perform(get("/api/v1/reports/mandatory-fees/summary").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.byApartment[0].apartmentId", is("101")));

            mockMvc.perform(get("/api/v1/reports/mandatory-fees/obligations").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items[0].id", is("99")))
                    .andExpect(jsonPath("$.data.items[0].apartmentId", is("101")));

            mockMvc.perform(get("/api/v1/reports/payments").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/reports/donations/summary").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.campaigns[0].donationCampaignId", is("7")));

            mockMvc.perform(get("/api/v1/reports/donations/7/payments").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk());

            // BQT/NV không dùng endpoint /me/* của cư dân
            mockMvc.perform(get("/api/v1/me/financial-summary").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/me/fee-obligations").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/me/payments").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/me/donations").header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void residentIsForbiddenFromBuildingReportsButCanAccessOwnMeFinancialEndpoints() throws Exception {
        for (String reportPath : List.of(
                "/api/v1/reports/dashboard",
                "/api/v1/reports/mandatory-fees/summary",
                "/api/v1/reports/mandatory-fees/obligations",
                "/api/v1/reports/payments",
                "/api/v1/reports/donations/summary",
                "/api/v1/reports/donations/7/payments"
        )) {
            mockMvc.perform(get(reportPath).header("Authorization", "Bearer " + residentToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));
        }

        when(reportService.getMyFinancialSummary(any(), isNull()))
                .thenReturn(new MyFinancialSummaryResponse(101L, "A-101",
                        new BigDecimal("420000"), BigDecimal.ZERO, new BigDecimal("420000"),
                        0, 1, 0, 0, new BigDecimal("200000"), 1));
        when(reportService.getMyFeeObligations(any(), isNull(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(reportService.getMyPayments(any(), isNull(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(reportService.getMyDonations(any(), isNull(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(reportService.getMyFeeObligations(any(), eq(102L), any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                        "Không được xem căn hộ khác", HttpStatus.FORBIDDEN));

        mockMvc.perform(get("/api/v1/me/financial-summary").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.apartmentId", is("101")))
                .andExpect(jsonPath("$.data.apartmentNumber", is("A-101")));

        mockMvc.perform(get("/api/v1/me/fee-obligations").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/payments").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/donations").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/fee-obligations?apartmentId=102").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("RESIDENT_APARTMENT_SCOPE_FORBIDDEN")));
    }
}
