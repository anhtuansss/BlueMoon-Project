package com.bluemoon.dto.response;

/**
 * Hồ sơ và nơi ở hiện tại của tài khoản đang đăng nhập (GET /me/residence).
 * household và apartment là null nếu cư dân chưa gắn với hộ/căn hộ nào.
 */
public record MyResidenceDto(String accountId, ResidentDto resident, HouseholdRef household, ApartmentDto apartment) {

    public record HouseholdRef(String householdId, String householdName) {}
}
