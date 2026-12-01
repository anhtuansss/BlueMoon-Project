package com.bluemoon.seed;

import com.bluemoon.entity.FeeType;
import com.bluemoon.repository.FeeTypeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeder dữ liệu mẫu cho Loại khoản thu (FeeType) theo yêu cầu Week 1 (Long - F05).
 */
@Component
public class FeeTypeDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(FeeTypeDataSeeder.class);
    private final FeeTypeRepository feeTypeRepository;

    public FeeTypeDataSeeder(FeeTypeRepository feeTypeRepository) {
        this.feeTypeRepository = feeTypeRepository;
    }

    @Override
    public void run(String... args) {
        if (feeTypeRepository.count() == 0) {
            log.info("Khởi tạo dữ liệu mặc định cho FeeType...");

            // Đóng góp tự nguyện nằm ở bảng DonationCampaign, FeeType chỉ chứa phí bắt buộc
            feeTypeRepository.saveAll(List.of(
                    feeType("Phí dịch vụ chung cư", "2500.00",
                            "Phí dịch vụ cơ bản thu theo diện tích căn hộ (2,500 đ/m2/tháng)"),
                    feeType("Phí quản lý chung cư", "7000.00",
                            "Phí quản lý vận hành thu theo diện tích căn hộ (7,000 đ/m2/tháng)")));
            log.info("Đã seed thành công 2 loại khoản thu mặc định.");
        }
    }

    private static FeeType feeType(String name, String unitPrice, String description) {
        FeeType feeType = new FeeType();
        feeType.setName(name);
        feeType.setDefaultUnitPrice(new BigDecimal(unitPrice));
        feeType.setUnit("VND/m2/tháng");
        feeType.setDescription(description);
        return feeType;
    }
}
