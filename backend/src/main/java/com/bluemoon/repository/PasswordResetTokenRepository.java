package com.bluemoon.repository;

import com.bluemoon.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    List<PasswordResetToken> findByAccountIdAndUsedAtIsNull(Long accountId);

    /** Số OTP đã được yêu cầu cho tài khoản kể từ mốc thời gian (kể cả đã dùng/đã vô hiệu): để giới hạn tần suất. */
    long countByAccountIdAndCreatedAtAfter(Long accountId, java.time.LocalDateTime since);

    Optional<PasswordResetToken> findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(Long accountId);
}
