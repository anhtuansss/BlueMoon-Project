package com.bluemoon.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sự kiện biến động cư trú (F04). Là lịch sử chỉ ghi thêm: không sửa, không xóa;
 * ngoại lệ duy nhất là bổ sung ngày kết thúc còn trống của tạm trú/tạm vắng.
 */
@Entity
// Viết thường để quy tắc đặt tên của Spring không đổi thành snake_case (bảng ResidenceChange trong schema)
@Table(name = "ResidenceChange")
public class ResidenceChange {

    public enum ChangeType {
        MOVE_IN, MOVE_OUT, TEMPORARY_RESIDENCE, TEMPORARY_ABSENCE;

        public boolean isTemporary() {
            return this == TEMPORARY_RESIDENCE || this == TEMPORARY_ABSENCE;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "residence_change_id")
    private Long residenceChangeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "person_id", nullable = false)
    private Person person;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id", nullable = false)
    private Apartment apartment;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false,
            columnDefinition = "ENUM('MOVE_IN','MOVE_OUT','TEMPORARY_RESIDENCE','TEMPORARY_ABSENCE')")
    private ChangeType changeType;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "recorded_by", nullable = false, updatable = false)
    private Long recordedBy;

    @Column(name = "recorded_at", nullable = false, updatable = false, columnDefinition = "DATETIME")
    private LocalDateTime recordedAt = LocalDateTime.now();

    public ResidenceChange() {}

    public ResidenceChange(Person person, Apartment apartment, ChangeType changeType, LocalDate effectiveFrom,
                           LocalDate effectiveTo, String notes, Long recordedBy) {
        this.person = person;
        this.apartment = apartment;
        this.changeType = changeType;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.notes = notes;
        this.recordedBy = recordedBy;
    }

    public Long getResidenceChangeId() { return residenceChangeId; }
    public Person getPerson() { return person; }
    public Apartment getApartment() { return apartment; }
    public ChangeType getChangeType() { return changeType; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
    public String getNotes() { return notes; }
    public Long getRecordedBy() { return recordedBy; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
}
