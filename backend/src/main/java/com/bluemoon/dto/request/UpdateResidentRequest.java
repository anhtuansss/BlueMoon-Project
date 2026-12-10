package com.bluemoon.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cập nhật một phần hồ sơ cư dân (PATCH).
 * Trường null: giữ nguyên. Chuỗi rỗng: xóa giá trị (trừ fullName).
 */
public class UpdateResidentRequest {

    @Size(max = 100, message = "Họ và tên tối đa 100 ký tự")
    private String fullName;

    @Pattern(regexp = "^\\s*$|^\\s*\\+?[0-9]{8,14}\\s*$", message = "Số điện thoại không hợp lệ")
    private String phone;

    @Email(message = "Email không hợp lệ")
    @Size(max = 254, message = "Email tối đa 254 ký tự")
    private String email;

    @Size(max = 20, message = "Số CMND/CCCD tối đa 20 ký tự")
    private String identityNumber;

    /** Mật khẩu hiện tại: bắt buộc khi cư dân đổi email (email là nơi nhận OTP đặt lại mật khẩu). */
    @Size(max = 100, message = "Mật khẩu tối đa 100 ký tự")
    private String currentPassword;

    public UpdateResidentRequest() {}

    public UpdateResidentRequest(String fullName, String phone, String email, String identityNumber) {
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.identityNumber = identityNumber;
    }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }

    public String getIdentityNumber() { return identityNumber; }
    public void setIdentityNumber(String identityNumber) { this.identityNumber = identityNumber; }
}
