package com.bluemoon.service;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.PasswordResetToken;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PasswordResetTokenRepository;
import com.bluemoon.service.support.OtpMailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Quên mật khẩu bằng OTP gửi tới email của hồ sơ (schema revised_5, quy tắc 7).
 * OTP 6 số, hiệu lực 10 phút, sai tối đa 5 lần, dùng một lần; yêu cầu mới vô hiệu hóa OTP cũ chưa dùng.
 * Cư dân tự đặt lại mật khẩu, BQT/NV không đặt hộ.
 */
@Service
public class PasswordResetService {

    static final int OTP_VALID_MINUTES = 10;
    static final int MAX_ATTEMPTS = 5;
    /** Giới hạn yêu cầu OTP cho mỗi tài khoản: tối đa 3 lần trong 15 phút, cách nhau tối thiểu 60 giây. */
    static final int MAX_REQUESTS_PER_WINDOW = 3;
    static final int REQUEST_WINDOW_MINUTES = 15;
    static final int MIN_SECONDS_BETWEEN_REQUESTS = 60;
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpMailSender mailSender;
    /** Gửi mail ở luồng riêng để thời gian phản hồi không phụ thuộc SMTP (tránh lộ tên đăng nhập qua độ trễ). */
    private final Executor mailExecutor;

    @Autowired
    public PasswordResetService(AccountRepository accountRepository,
                                PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder,
                                OtpMailSender mailSender) {
        this(accountRepository, tokenRepository, passwordEncoder, mailSender, Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "otp-mail");
            t.setDaemon(true);
            return t;
        }));
    }

    PasswordResetService(AccountRepository accountRepository,
                         PasswordResetTokenRepository tokenRepository,
                         PasswordEncoder passwordEncoder,
                         OtpMailSender mailSender,
                         Executor mailExecutor) {
        this.accountRepository = accountRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.mailExecutor = mailExecutor;
    }

    /**
     * Luôn trả về bình thường dù tài khoản có tồn tại hay không, để không lộ tên đăng nhập.
     * Mọi nhánh đều tốn một lần băm BCrypt và không chờ SMTP, nên thời gian phản hồi không phân biệt được.
     */
    @Transactional
    public void requestOtp(String username) {
        String name = username == null ? "" : username.trim();
        Account account = accountRepository.findByUsername(name).orElse(null);
        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));
        String otpHash = passwordEncoder.encode(otp);

        if (account == null || !Boolean.TRUE.equals(account.getIsActive()) || account.getPerson() == null) {
            return;
        }
        String email = account.getPerson().getEmail();
        if (email == null || email.isBlank()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        if (isRateLimited(account.getAccountId(), now)) {
            log.warn("Bỏ qua yêu cầu OTP của tài khoản #{}: vượt giới hạn tần suất", account.getAccountId());
            return;
        }

        for (PasswordResetToken old : tokenRepository.findByAccountIdAndUsedAtIsNull(account.getAccountId())) {
            old.setUsedAt(now);
        }

        PasswordResetToken token = new PasswordResetToken();
        token.setAccountId(account.getAccountId());
        token.setOtpHash(otpHash);
        token.setCreatedAt(now);
        token.setExpiresAt(now.plusMinutes(OTP_VALID_MINUTES));
        tokenRepository.save(token);

        sendAfterCommit(email.trim(), account.getPerson().getFullName(), otp);
    }

    private boolean isRateLimited(Long accountId, LocalDateTime now) {
        if (tokenRepository.countByAccountIdAndCreatedAtAfter(accountId, now.minusMinutes(REQUEST_WINDOW_MINUTES))
                >= MAX_REQUESTS_PER_WINDOW) {
            return true;
        }
        return tokenRepository
                .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(accountId)
                .map(t -> t.getCreatedAt().isAfter(now.minusSeconds(MIN_SECONDS_BETWEEN_REQUESTS)))
                .orElse(false);
    }

    /** Chỉ gửi mail sau khi OTP đã được lưu thành công, và ở luồng riêng. */
    private void sendAfterCommit(String email, String fullName, String otp) {
        Runnable send = () -> mailExecutor.execute(() -> {
            try {
                mailSender.sendOtp(email, fullName, otp, OTP_VALID_MINUTES);
            } catch (RuntimeException ex) {
                log.error("Gửi OTP thất bại", ex);
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    /** Lần nhập sai vẫn phải được ghi nhận, nên không rollback khi ném AppException. */
    @Transactional(noRollbackFor = AppException.class)
    public void resetPassword(String username, String otp, String newPassword) {
        Account account = accountRepository.findByUsername(username == null ? "" : username.trim())
                .filter(a -> Boolean.TRUE.equals(a.getIsActive()))
                .orElseThrow(PasswordResetService::invalidOtp);

        PasswordResetToken token = tokenRepository
                .findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(account.getAccountId())
                .orElseThrow(PasswordResetService::invalidOtp);

        LocalDateTime now = LocalDateTime.now();
        if (token.getExpiresAt().isBefore(now) || token.getAttemptCount() >= MAX_ATTEMPTS) {
            throw invalidOtp();
        }
        if (otp == null || !passwordEncoder.matches(otp.trim(), token.getOtpHash())) {
            token.setAttemptCount(token.getAttemptCount() + 1);
            tokenRepository.save(token);
            throw invalidOtp();
        }

        token.setUsedAt(now);
        tokenRepository.save(token);
        account.setPasswordHash(passwordEncoder.encode(newPassword));
        account.setMustChangePassword(false);
        account.setUpdatedBy(account.getAccountId());
        accountRepository.save(account);
    }

    private static AppException invalidOtp() {
        return new AppException("INVALID_OTP", "Mã OTP không đúng hoặc đã hết hạn", HttpStatus.BAD_REQUEST);
    }
}
