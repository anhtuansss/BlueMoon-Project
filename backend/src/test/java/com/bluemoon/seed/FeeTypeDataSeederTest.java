package com.bluemoon.seed;

import com.bluemoon.entity.FeeType;
import com.bluemoon.repository.FeeTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeeTypeDataSeederTest {

    @Mock
    private FeeTypeRepository feeTypeRepository;

    @InjectMocks
    private FeeTypeDataSeeder seeder;

    @Test
    void seedsBothDefaultFeeTypesWhenDatabaseIsEmpty() {
        when(feeTypeRepository.findAll()).thenReturn(List.of());

        seeder.seedDefaultFeeTypes();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FeeType>> captor = ArgumentCaptor.forClass(List.class);
        verify(feeTypeRepository, times(1)).saveAll(captor.capture());

        List<FeeType> created = captor.getValue();
        assertEquals(2, created.size());

        FeeType serviceFee = created.get(0);
        assertEquals("Phí dịch vụ", serviceFee.getName());
        assertEquals(new BigDecimal("2500.00"), serviceFee.getDefaultUnitPrice());
        assertEquals("VND/m2/tháng", serviceFee.getUnit());
        assertTrue(serviceFee.getIsActive());

        FeeType managementFee = created.get(1);
        assertEquals("Phí quản lý", managementFee.getName());
        assertEquals(new BigDecimal("7000.00"), managementFee.getDefaultUnitPrice());
        assertEquals("VND/m2/tháng", managementFee.getUnit());
        assertTrue(managementFee.getIsActive());
    }

    @Test
    void runningSeederRepeatedlyIsIdempotentAndDoesNotDuplicate() {
        FeeType f1 = existing("Phí dịch vụ", "2500.00");
        FeeType f2 = existing("Phí quản lý", "7000.00");
        when(feeTypeRepository.findAll()).thenReturn(List.of(f1, f2));

        seeder.seedDefaultFeeTypes();
        seeder.seedDefaultFeeTypes();

        verify(feeTypeRepository, never()).saveAll(any());
        verify(feeTypeRepository, never()).save(any());
    }

    @Test
    void seedsOnlyMissingDefaultAndPreservesBqtCustomizedPrice() {
        FeeType customizedServiceFee = existing("Phí dịch vụ", "3200.00");
        when(feeTypeRepository.findAll()).thenReturn(List.of(customizedServiceFee));

        seeder.seedDefaultFeeTypes();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FeeType>> captor = ArgumentCaptor.forClass(List.class);
        verify(feeTypeRepository, times(1)).saveAll(captor.capture());

        List<FeeType> created = captor.getValue();
        assertEquals(1, created.size());
        assertEquals("Phí quản lý", created.getFirst().getName());
        assertEquals(new BigDecimal("7000.00"), created.getFirst().getDefaultUnitPrice());
        // Đơn giá BQT đã sửa trước đó vẫn giữ nguyên 3200.00
        assertEquals(new BigDecimal("3200.00"), customizedServiceFee.getDefaultUnitPrice());
    }

    @Test
    void recognizesLegacySuffixNamesWithoutInsertingDuplicates() {
        FeeType legacy1 = existing("Phí dịch vụ chung cư", "2500.00");
        FeeType legacy2 = existing("Phí quản lý chung cư", "7000.00");
        when(feeTypeRepository.findAll()).thenReturn(List.of(legacy1, legacy2));

        seeder.seedDefaultFeeTypes();

        verify(feeTypeRepository, never()).saveAll(any());
    }

    @Test
    void doesNotCrashApplicationStartupWhenDatabaseIsUnreachable() {
        when(feeTypeRepository.findAll()).thenThrow(new DataAccessResourceFailureException("MySQL offline"));

        assertDoesNotThrow(() -> seeder.run());
    }

    private static FeeType existing(String name, String price) {
        FeeType ft = new FeeType();
        ft.setId(1L);
        ft.setName(name);
        ft.setDefaultUnitPrice(new BigDecimal(price));
        ft.setUnit("VND/m2/tháng");
        ft.setIsActive(true);
        return ft;
    }
}
