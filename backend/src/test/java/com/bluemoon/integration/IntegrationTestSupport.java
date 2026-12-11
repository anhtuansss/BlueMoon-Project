package com.bluemoon.integration;

import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.UserPrincipal;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Nền chung cho integration test F02-F04: server thật, JWT thật, MySQL thật.
 *
 * <p>Mỗi lần chạy, database test bị XÓA và dựng lại từ {@code database/BlueMoonV1_schema_revised_5.sql}.
 * Tên database bắt buộc kết thúc bằng {@code _it} để không xóa nhầm database đang dùng.
 * Test chỉ chạy khi có biến môi trường {@code BLUEMOON_IT_DB_PORT}, nếu không sẽ được bỏ qua.
 *
 * <p>Biến tùy chọn: {@code BLUEMOON_IT_DB_HOST} (localhost), {@code BLUEMOON_IT_DB_NAME} (bluemoon_it),
 * {@code BLUEMOON_IT_DB_USERNAME} (root), {@code BLUEMOON_IT_DB_PASSWORD} (rỗng).
 *
 * <p>Chạy từ thư mục backend:
 * <pre>
 * macOS/Linux: BLUEMOON_IT_DB_PORT=3306 ./mvnw test -Dtest='*IntegrationTest'
 * PowerShell:  $env:BLUEMOON_IT_DB_PORT="3306"; .\mvnw.cmd test "-Dtest=*IntegrationTest"
 * </pre>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class IntegrationTestSupport {

    private static boolean databaseReady;

    @Autowired
    private DataSource dataSource;
    @Autowired
    private JwtTokenProvider tokenProvider;
    @Value("${local.server.port}")
    private int port;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    protected JdbcTemplate jdbc;
    protected String bqt;
    protected String staff;
    /** Tài khoản cư dân có personId 3. */
    protected String resident;
    /** Tài khoản cư dân có personId 4. */
    protected String otherResident;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String host = env("BLUEMOON_IT_DB_HOST", "localhost");
        String port = env("BLUEMOON_IT_DB_PORT", "3306");
        String name = env("BLUEMOON_IT_DB_NAME", "bluemoon_it");
        String username = env("BLUEMOON_IT_DB_USERNAME", "root");
        String password = env("BLUEMOON_IT_DB_PASSWORD", "");
        String options = "?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true&characterEncoding=UTF-8";
        String server = "jdbc:mysql://" + host + ":" + port + "/";

        rebuildDatabase(server + options, server + name + options, name, username, password);

        registry.add("spring.datasource.url", () -> server + name + options);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        // Không cho Hibernate tự thêm cột/bảng: ánh xạ phải khớp đúng schema chuẩn
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        // F06: cấu hình SePay chỉ dùng cho test (không phải tài khoản thật)
        registry.add("sepay.api.key", () -> SEPAY_TEST_KEY);
        registry.add("sepay.bank.id", () -> "TESTBANK");
        registry.add("sepay.bank.account-number", () -> SEPAY_TEST_ACCOUNT);
        registry.add("sepay.bank.account-name", () -> "BLUEMOON TEST");
    }

    private static synchronized void rebuildDatabase(String serverUrl, String databaseUrl, String name,
                                                     String username, String password) {
        if (databaseReady) {
            return;
        }
        if (!name.matches("[A-Za-z0-9_]+_it")) {
            throw new IllegalStateException("Database test phải có tên kết thúc bằng _it, nhận được: " + name);
        }
        try {
            // bỏ các lệnh trỏ vào database BlueMoonV1 để chạy script trong database test
            String script = Files.readString(Path.of("..", "database", "BlueMoonV1_schema_revised_5.sql"), StandardCharsets.UTF_8)
                    .replaceAll("(?m)^(CREATE DATABASE|ALTER DATABASE|USE)\\b[^;]*;", "");
            try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS " + name);
                statement.execute("CREATE DATABASE " + name + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            }
            try (Connection connection = DriverManager.getConnection(databaseUrl, username, password)) {
                ScriptUtils.executeSqlScript(connection,
                        new ByteArrayResource(script.getBytes(StandardCharsets.UTF_8)));
            }
            databaseReady = true;
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Không dựng được database test " + name, e);
        }
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    @BeforeEach
    void resetData() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String table : List.of("BankTransaction", "Payment", "PaymentRequest", "FeeObligationHistory", "FeeObligation",
                        "CollectionCampaign", "DonationCampaign", "ResidenceChange", "HouseholdPerson", "HouseholdApartment",
                        "Household", "Apartment", "Account", "Person")) {
                    statement.execute("TRUNCATE TABLE " + table);
                }
                statement.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });
        bqt = account(1, "bqt", "BQT");
        staff = account(2, "nv", "NV");
        resident = account(3, "cudan", "RESIDENT");
        otherResident = account(4, "cudan2", "RESIDENT");
    }

    /** Tạo Person + Account cùng ID và trả về JWT của tài khoản đó. */
    private String account(long id, String username, String role) {
        jdbc.update("INSERT INTO Person (person_id, full_name) VALUES (?, ?)", id, "Test " + username);
        jdbc.update("INSERT INTO Account (account_id, person_id, username, password_hash, role, must_change_password) VALUES (?, ?, ?, 'x', ?, FALSE)",
                id, id, username, role);
        return tokenProvider.generateToken(new UserPrincipal(id, id, username, "", role));
    }

    // ---------- gọi API ----------

    protected record Response(int status, String body) {
        <T> T read(String path) {
            return JsonPath.using(Configuration.builder().options(Option.DEFAULT_PATH_LEAF_TO_NULL).build())
                    .parse(body).read(path);
        }

        String errorCode() {
            return body == null || body.isBlank() ? null : read("$.error.code");
        }
    }

    protected static final String SEPAY_TEST_KEY = "integration-test-key";
    protected static final String SEPAY_TEST_ACCOUNT = "0000123456789";

    protected Response call(String method, String path, String token, Map<String, ?> body) {
        return send(method, path, token == null ? null : "Bearer " + token, body);
    }

    /** Gửi webhook như SePay: header "Authorization: Apikey <key>", tiền vào đúng tài khoản cấu hình. */
    protected Response sepayWebhook(long transactionId, Object amount, String content) {
        return sepayWebhook(body("id", transactionId, "gateway", "TESTBANK", "transactionDate", "2026-12-01 10:15:30",
                "accountNumber", SEPAY_TEST_ACCOUNT, "transferType", "in", "transferAmount", amount, "content", content));
    }

    protected Response sepayWebhook(Map<String, ?> payload) {
        return send("POST", "/integrations/sepay/webhook", "Apikey " + SEPAY_TEST_KEY, payload);
    }

    protected Response send(String method, String path, String authorization, Map<String, ?> body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json(body), StandardCharsets.UTF_8));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        try {
            HttpResponse<String> response = http.send(request.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(response.statusCode(), response.body());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected Response get(String path, String token) {
        return call("GET", path, token, null);
    }

    protected Response post(String path, String token, Map<String, ?> body) {
        return call("POST", path, token, body);
    }

    /** Map JSON cho phép giá trị null: body("key", value, ...). */
    protected static Map<String, Object> body(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static String json(Map<String, ?> map) {
        List<String> fields = new ArrayList<>();
        map.forEach((key, value) -> fields.add(quote(key) + ":"
                + (value == null ? "null"
                : value instanceof Number || value instanceof Boolean ? value.toString() : quote(value.toString()))));
        return "{" + String.join(",", fields) + "}";
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    protected static Response expect(Response response, int status) {
        assertEquals(status, response.status(), response.body());
        return response;
    }

    protected static void expectError(Response response, int status, String code) {
        expect(response, status);
        assertEquals(code, response.errorCode(), response.body());
    }

    // ---------- dữ liệu mẫu, tạo qua API ----------

    protected static String day(int daysAgo) {
        return LocalDate.now().minusDays(daysAgo).toString();
    }

    protected String apartment(String number) {
        return expect(post("/apartments", staff, body("apartmentNumber", number, "area", 60)), 201)
                .read("$.data.apartmentId");
    }

    protected String person(String name) {
        return expect(post("/residents", staff, body("fullName", name)), 201).read("$.data.personId");
    }

    protected String createHousehold(String apartmentId, int startedDaysAgo) {
        return expect(post("/households", staff, body("householdName", "Hộ " + apartmentId,
                "apartmentId", apartmentId, "startDate", day(startedDaysAgo))), 201).read("$.data.householdId");
    }

    protected Response join(String householdId, String personId, int daysAgo) {
        return post("/households/" + householdId + "/members", staff,
                body("personId", personId, "startDate", day(daysAgo)));
    }

    protected Response moveOut(String householdId, int daysAgo) {
        return post("/households/" + householdId + "/move-out", staff, body("effectiveDate", day(daysAgo)));
    }

    protected Response temporary(String personId, String apartmentId, String type, String from, String to) {
        return post("/residence-changes", staff, body("personId", personId, "apartmentId", apartmentId,
                "changeType", type, "effectiveFrom", from, "effectiveTo", to));
    }

    protected Response endChange(String changeId, int daysAgo) {
        return post("/residence-changes/" + changeId + "/end", staff, body("effectiveTo", day(daysAgo)));
    }

    protected Response deactivate(String apartmentId) {
        return call("DELETE", "/apartments/" + apartmentId, staff, null);
    }

    protected int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ---------- gọi đồng thời ----------

    /** Chạy các yêu cầu cùng một lúc, kết quả theo đúng thứ tự truyền vào. */
    protected static List<Response> together(List<Callable<Response>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Response>> futures = new ArrayList<>();
            for (Callable<Response> task : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Response> results = new ArrayList<>();
            for (Future<Response> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
