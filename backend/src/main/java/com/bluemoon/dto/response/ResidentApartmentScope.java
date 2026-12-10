package com.bluemoon.dto.response;

public class ResidentApartmentScope {
    private Long accountId;
    private Long personId;
    private Long apartmentId;
    private Long householdId;

    public ResidentApartmentScope() {}

    public ResidentApartmentScope(Long accountId, Long personId, Long apartmentId, Long householdId) {
        this(accountId, personId, apartmentId);
        this.householdId = householdId;
    }

    public ResidentApartmentScope(Long accountId, Long personId, Long apartmentId) {
        this.accountId = accountId;
        this.personId = personId;
        this.apartmentId = apartmentId;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public Long getPersonId() {
        return personId;
    }

    public void setPersonId(Long personId) {
        this.personId = personId;
    }

    public Long getHouseholdId() {
        return householdId;
    }

    public void setHouseholdId(Long householdId) {
        this.householdId = householdId;
    }

    public Long getApartmentId() {
        return apartmentId;
    }

    public void setApartmentId(Long apartmentId) {
        this.apartmentId = apartmentId;
    }
}
