package com.bluemoon.seed;

import com.bluemoon.entity.FeeType;
import com.bluemoon.repository.FeeTypeRepository;
import jakarta.persistence.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seeder khởi tạo an toàn (idempotent) 2 loại phí bắt buộc mặc định cho Module F05 (W1-10):
 * 1. Phí dịch vụ: 2,500.00 VND/m2/tháng
 * 2. Phí quản lý: 7,000.00 VND/m2/tháng
 *
 * Quy tắc an toàn:
 * - Kiểm tra độc lập từng loại phí (nhận diện cả tên chuẩn và tên mở rộng "chung cư").
 * - Nếu loại phí đã tồn tại, tuyệt đối không tạo bản ghi trùng và không ghi đè đơn giá BQT đã chỉnh sửa.
 * - Không làm sập ứng dụng khi khởi động nếu MySQL tạm thời chưa kết nối được (tương thích initialization-fail-timeout=-1).
 */
@Component
public class FeeTypeDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(FeeTypeDataSeeder.class);

    public static final String SERVICE_FEE_NAME = "Phí dịch vụ";
    public static final BigDecimal SERVICE_FEE_DEFAULT_PRICE = new BigDecimal("2500.00");

    public static final String MANAGEMENT_FEE_NAME = "Phí quản lý";
    public static final BigDecimal MANAGEMENT_FEE_DEFAULT_PRICE = new BigDecimal("7000.00");

    public static final String DEFAULT_FEE_UNIT = "VND/m2/tháng";

    private static final Set<String> SERVICE_FEE_ALIASES = Set.of(
            normalize("Phí dịch vụ"),
            normalize("Phí dịch vụ chung cư")
    );

    private static final Set<String> MANAGEMENT_FEE_ALIASES = Set.of(
            normalize("Phí quản lý"),
            normalize("Phí quản lý chung cư")
    );

    private final FeeTypeRepository feeTypeRepository;

    public FeeTypeDataSeeder(FeeTypeRepository feeTypeRepository) {
        this.feeTypeRepository = feeTypeRepository;
    }

    @Override
    public void run(String... args) {
        try {
            seedDefaultFeeTypes();
        } catch (DataAccessException | PersistenceException ex) {
            log.warn("Không thể chạy FeeTypeDataSeeder lúc khởi động (CSDL chưa sẵn sàng): {}", ex.getMessage());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void seedDefaultFeeTypes() {
        List<FeeType> existingFeeTypes = feeTypeRepository.findAll();
        Set<String> existingNames = existingFeeTypes.stream()
                .map(FeeType::getName)
                .filter(name -> name != null && !name.isBlank())
                .map(FeeTypeDataSeeder::normalize)
                .collect(Collectors.toSet());

        List<FeeType> toCreate = new ArrayList<>(2);

        if (existingNames.stream().noneMatch(SERVICE_FEE_ALIASES::contains)) {
            toCreate.add(buildFeeType(
                    SERVICE_FEE_NAME,
                    SERVICE_FEE_DEFAULT_PRICE,
                    "Phí dịch vụ chung cư định kỳ tính theo diện tích căn hộ (mặc định 2.500 VND/m²/tháng)"
            ));
        }

        if (existingNames.stream().noneMatch(MANAGEMENT_FEE_ALIASES::contains)) {
            toCreate.add(buildFeeType(
                    MANAGEMENT_FEE_NAME,
                    MANAGEMENT_FEE_DEFAULT_PRICE,
                    "Phí quản lý vận hành nhà chung cư tính theo diện tích căn hộ (mặc định 7.000 VND/m²/tháng)"
            ));
        }

        if (!toCreate.isEmpty()) {
            feeTypeRepository.saveAll(toCreate);
            log.info("Đã seed {} loại phí bắt buộc mặc định: {}",
                    toCreate.size(),
                    toCreate.stream().map(FeeType::getName).toList());
        } else {
            log.debug("Hai loại phí bắt buộc mặc định đã tồn tại, bỏ qua bước seed.");
        }
    }

    private static FeeType buildFeeType(String name, BigDecimal defaultUnitPrice, String description) {
        FeeType feeType = new FeeType();
        feeType.setName(name);
        feeType.setDefaultUnitPrice(defaultUnitPrice);
        feeType.setUnit(DEFAULT_FEE_UNIT);
        feeType.setIsActive(true);
        feeType.setDescription(description);
        return feeType;
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
