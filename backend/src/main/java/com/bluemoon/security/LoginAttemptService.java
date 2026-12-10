package com.bluemoon.security;

import com.bluemoon.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Giới hạn đăng nhập sai để chống dò mật khẩu: sai {@value #MAX_FAILURES} lần trong
 * {@value #WINDOW_MINUTES} phút thì khóa đăng nhập tên đó {@value #LOCK_MINUTES} phút.
 * Lưu trong bộ nhớ (mất khi khởi động lại), tính cả tên đăng nhập không tồn tại để không lộ tên nào có thật.
 */
@Service
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final int WINDOW_MINUTES = 15;
    static final int LOCK_MINUTES = 5;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private record Entry(int failures, Instant windowStart, Instant lockedUntil) {}

    private final Map<String, Entry> entries = new HashMap<>();

    /** Ném 429 nếu tên đăng nhập đang bị khóa. */
    public synchronized void assertNotLocked(String username) {
        Entry entry = entries.get(key(username));
        if (entry != null && entry.lockedUntil() != null && entry.lockedUntil().isAfter(Instant.now())) {
            long seconds = Duration.between(Instant.now(), entry.lockedUntil()).toSeconds() + 1;
            throw new AppException("TOO_MANY_LOGIN_ATTEMPTS",
                    "Đăng nhập sai quá nhiều lần. Vui lòng thử lại sau " + ((seconds + 59) / 60) + " phút",
                    HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    public synchronized void recordFailure(String username) {
        Instant now = Instant.now();
        if (entries.size() > CLEANUP_THRESHOLD) {
            entries.values().removeIf(e -> e.lockedUntil() == null
                    ? e.windowStart().plus(Duration.ofMinutes(WINDOW_MINUTES)).isBefore(now)
                    : e.lockedUntil().isBefore(now));
        }
        String key = key(username);
        Entry entry = entries.get(key);
        if (entry == null || entry.windowStart().plus(Duration.ofMinutes(WINDOW_MINUTES)).isBefore(now)
                || (entry.lockedUntil() != null && entry.lockedUntil().isBefore(now))) {
            entry = new Entry(0, now, null);
        }
        int failures = entry.failures() + 1;
        Instant lockedUntil = failures >= MAX_FAILURES ? now.plus(Duration.ofMinutes(LOCK_MINUTES)) : null;
        entries.put(key, new Entry(failures, entry.windowStart(), lockedUntil));
    }

    public synchronized void recordSuccess(String username) {
        entries.remove(key(username));
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
