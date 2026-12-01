package com.bluemoon.service.support;

import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.security.UserPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;

/**
 * Tiện ích dùng chung trong module F02–F03.
 */
public final class ResidenceSupport {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String RESIDENT_ROLE = "RESIDENT";

    private ResidenceSupport() {}

    public static PageRequest pageRequest(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), sort);
    }

    public static boolean isResident(UserPrincipal viewer) {
        return RESIDENT_ROLE.equals(viewer.getRole());
    }

    public static AppException scopeForbidden() {
        return new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                "Bạn chỉ được truy cập dữ liệu của chính mình", HttpStatus.FORBIDDEN);
    }

    /** Chuỗi rỗng được coi là không có giá trị (identity_number là UNIQUE nên không được lưu ""). */
    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static String keywordOrEmpty(String keyword) {
        return keyword == null ? "" : keyword.trim();
    }

    /** Ngày bắt đầu cư trú: mặc định hôm nay, không nhận ngày trong tương lai. */
    public static LocalDate resolveStartDate(LocalDate requested) {
        LocalDate today = LocalDate.now();
        if (requested == null) {
            return today;
        }
        if (requested.isAfter(today)) {
            throw new AppException("INVALID_START_DATE", "Ngày bắt đầu không được ở tương lai", HttpStatus.BAD_REQUEST);
        }
        return requested;
    }

    /** Ngày kết thúc cư trú: mặc định hôm nay, không ở tương lai, không trước ngày bắt đầu. */
    public static LocalDate resolveEndDate(LocalDate requested, LocalDate startDate) {
        LocalDate endDate = requested == null ? LocalDate.now() : requested;
        if (endDate.isAfter(LocalDate.now())) {
            throw invalidEndDate("Ngày kết thúc không được ở tương lai");
        }
        if (endDate.isBefore(startDate)) {
            throw invalidEndDate("Ngày kết thúc không được trước ngày bắt đầu");
        }
        return endDate;
    }

    public static AppException invalidStartDate(String message) {
        return new AppException("INVALID_START_DATE", message, HttpStatus.BAD_REQUEST);
    }

    public static AppException invalidEndDate(String message) {
        return new AppException("INVALID_END_DATE", message, HttpStatus.BAD_REQUEST);
    }

    public static ApartmentDto toDto(Apartment apartment) {
        return new ApartmentDto(
                String.valueOf(apartment.getApartmentId()),
                apartment.getApartmentNumber(),
                apartment.getArea(),
                apartment.getIsActive()
        );
    }

    public static ResidentDto toDto(Person person) {
        return new ResidentDto(
                String.valueOf(person.getPersonId()),
                person.getFullName(),
                person.getPhone(),
                person.getEmail(),
                person.getIdentityNumber()
        );
    }
}
