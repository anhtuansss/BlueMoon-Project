package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Toàn bộ ứng dụng khởi động được trên MySQL thật. Cách chạy: xem {@link IntegrationTestSupport}. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ApplicationContextIntegrationTest extends IntegrationTestSupport {

    @Test
    void contextLoads() {
    }
}
