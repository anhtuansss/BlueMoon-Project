package com.bluemoon.service.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Gửi email OTP quên mật khẩu qua SMTP (cấu hình spring.mail.*).
 * Khi chưa cấu hình SMTP (môi trường dev/demo), OTP được ghi vào log của backend nếu app.mail.log-otp=true
 * (mặc định), để vẫn thử được luồng quên mật khẩu. Đã cấu hình SMTP thì OTP KHÔNG BAO GIỜ được ghi vào log,
 * kể cả khi gửi mail thất bại, nên không phụ thuộc việc nhớ tắt cờ khi triển khai.
 */
@Component
public class OtpMailSender {

    private static final Logger log = LoggerFactory.getLogger(OtpMailSender.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;
    private final boolean logOtp;
    private final boolean smtpConfigured;

    public OtpMailSender(ObjectProvider<JavaMailSender> mailSender,
                         @Value("${app.mail.from:no-reply@bluemoon.local}") String from,
                         @Value("${app.mail.log-otp:true}") boolean logOtp,
                         @Value("${spring.mail.host:}") String smtpHost) {
        this.mailSender = mailSender;
        this.smtpConfigured = smtpHost != null && !smtpHost.isBlank();
        this.from = from;
        this.logOtp = logOtp;
    }

    /** @return true nếu đã gửi email thật. */
    public boolean sendOtp(String toEmail, String fullName, String otp, int validMinutes) {
        String body = "Xin chào " + fullName + ",\n\nMã OTP đặt lại mật khẩu BlueMoon của bạn là: " + otp
                + "\nMã có hiệu lực " + validMinutes + " phút và chỉ dùng được một lần."
                + "\nNếu bạn không yêu cầu, hãy bỏ qua email này.";
        JavaMailSender sender = smtpConfigured ? mailSender.getIfAvailable() : null;
        if (sender == null) {
            if (logOtp) {
                log.warn("[DEV] Chưa cấu hình SMTP, không gửi email tới {}. OTP đặt lại mật khẩu: {}", toEmail, otp);
            } else {
                log.warn("Chưa cấu hình SMTP (spring.mail.host), không thể gửi OTP tới {}", toEmail);
            }
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(toEmail);
            message.setSubject("BlueMoon - Mã OTP đặt lại mật khẩu");
            message.setText(body);
            sender.send(message);
            return true;
        } catch (MailException ex) {
            log.error("Gửi email OTP tới {} thất bại: {}", toEmail, ex.getMessage());
            return false;
        }
    }
}
