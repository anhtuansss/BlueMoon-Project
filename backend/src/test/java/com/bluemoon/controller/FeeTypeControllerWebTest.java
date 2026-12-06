package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.fee.FeeTypeDto;
import com.bluemoon.exception.AppException;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.FeeTypeService;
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
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FeeTypeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class, TokenBlacklistService.class, GlobalExceptionHandler.class})
class FeeTypeControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private FeeTypeService feeTypeService;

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
    void getFeeTypesReturnsStringIdsForStaffAndBqtAndForbidsResident() throws Exception {
        FeeTypeDto dto1 = new FeeTypeDto();
        dto1.setId(1L);
        dto1.setName("Phí dịch vụ");
        dto1.setDefaultUnitPrice(new BigDecimal("2500.00"));
        dto1.setUnit("VND/m2/tháng");
        dto1.setIsActive(true);

        FeeTypeDto dto2 = new FeeTypeDto();
        dto2.setId(2L);
        dto2.setName("Phí quản lý");
        dto2.setDefaultUnitPrice(new BigDecimal("7000.00"));
        dto2.setUnit("VND/m2/tháng");
        dto2.setIsActive(true);

        when(feeTypeService.getActiveFeeTypes()).thenReturn(List.of(dto1, dto2));

        mockMvc.perform(get("/api/v1/fee-types")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id", is("1")))
                .andExpect(jsonPath("$.data[0].name", is("Phí dịch vụ")))
                .andExpect(jsonPath("$.data[0].defaultUnitPrice", is(2500.0)))
                .andExpect(jsonPath("$.data[1].id", is("2")))
                .andExpect(jsonPath("$.data[1].name", is("Phí quản lý")))
                .andExpect(jsonPath("$.data[1].defaultUnitPrice", is(7000.0)));

        mockMvc.perform(get("/api/v1/fee-types")
                        .header("Authorization", "Bearer " + tokenFor(3L, "RESIDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));
    }

    @Test
    void getFeeTypeByIdReturnsNotFoundWhenMissing() throws Exception {
        when(feeTypeService.getFeeTypeById(99L))
                .thenThrow(new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/v1/fee-types/99")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code", is("FEE_TYPE_NOT_FOUND")));
    }

    @Test
    void patchDefaultPriceAllowedOnlyForBqtAndValidatesInput() throws Exception {
        FeeTypeDto updated = new FeeTypeDto();
        updated.setId(2L);
        updated.setName("Phí quản lý");
        updated.setDefaultUnitPrice(new BigDecimal("7500.00"));
        updated.setUnit("VND/m2/tháng");
        updated.setIsActive(true);

        when(feeTypeService.updateDefaultUnitPrice(eq(2L), eq(new BigDecimal("7500"))))
                .thenReturn(updated);

        // BQT được phép sửa đơn giá mặc định
        mockMvc.perform(patch("/api/v1/fee-types/2/default-price")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultUnitPrice\": 7500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is("2")))
                .andExpect(jsonPath("$.data.defaultUnitPrice", is(7500.0)));

        // NV không có quyền sửa đơn giá mặc định -> 403 FORBIDDEN
        mockMvc.perform(patch("/api/v1/fee-types/2/default-price")
                        .header("Authorization", "Bearer " + tokenFor(2L, "NV"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultUnitPrice\": 7500}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        // Đơn giá âm -> 400 VALIDATION_FAILED
        mockMvc.perform(patch("/api/v1/fee-types/2/default-price")
                        .header("Authorization", "Bearer " + tokenFor(1L, "BQT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultUnitPrice\": -10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code", is("VALIDATION_FAILED")));
    }
}
