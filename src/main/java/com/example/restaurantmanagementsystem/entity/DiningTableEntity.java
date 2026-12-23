package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "dining_tables")
public class DiningTableEntity {

    @Id
    private Integer id;

    @Column(nullable = false, length = 16)
    private String status = "FREE";

    @Column(name = "reservation_at_millis")
    private Long reservationAtMillis;

    @Column(name = "reservation_customer_name", length = 100)
    private String reservationCustomerName;

    @Column(name = "reservation_customer_phone", length = 20)
    private String reservationCustomerPhone;

    @Column(name = "failed_reservation_phone_attempts", nullable = false)
    private int failedReservationPhoneAttempts;

    @Column(name = "reservation_phone_locked_until_millis", nullable = false)
    private long reservationPhoneLockedUntilMillis;

    @Column(name = "active_session_id", length = 100)
    private String activeSessionId;

    @Column(name = "access_code", length = 3)
    private String accessCode;

    @Column(name = "failed_access_code_attempts", nullable = false)
    private int failedAccessCodeAttempts;

    @Column(name = "access_code_locked_until_millis", nullable = false)
    private long accessCodeLockedUntilMillis;

    @Column(name = "started_at_millis", nullable = false)
    private long startedAtMillis;

    @Column(name = "unlock_request_id")
    private Long unlockRequestId;

    @Column(name = "unlock_requested_at_millis")
    private Long unlockRequestedAtMillis;

    @Version
    @Column(nullable = false)
    private long version;

    protected DiningTableEntity() {
    }

    public DiningTableEntity(int id) {
        this.id = id;
    }

    public Integer getId() { return id; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getReservationAtMillis() { return reservationAtMillis; }
    public void setReservationAtMillis(Long value) { this.reservationAtMillis = value; }
    public String getReservationCustomerName() { return reservationCustomerName; }
    public void setReservationCustomerName(String value) { this.reservationCustomerName = value; }
    public String getReservationCustomerPhone() { return reservationCustomerPhone; }
    public void setReservationCustomerPhone(String value) { this.reservationCustomerPhone = value; }
    public int getFailedReservationPhoneAttempts() { return failedReservationPhoneAttempts; }
    public void setFailedReservationPhoneAttempts(int value) { this.failedReservationPhoneAttempts = value; }
    public long getReservationPhoneLockedUntilMillis() { return reservationPhoneLockedUntilMillis; }
    public void setReservationPhoneLockedUntilMillis(long value) { this.reservationPhoneLockedUntilMillis = value; }
    public String getActiveSessionId() { return activeSessionId; }
    public void setActiveSessionId(String value) { this.activeSessionId = value; }
    public String getAccessCode() { return accessCode; }
    public void setAccessCode(String value) { this.accessCode = value; }
    public int getFailedAccessCodeAttempts() { return failedAccessCodeAttempts; }
    public void setFailedAccessCodeAttempts(int value) { this.failedAccessCodeAttempts = value; }
    public long getAccessCodeLockedUntilMillis() { return accessCodeLockedUntilMillis; }
    public void setAccessCodeLockedUntilMillis(long value) { this.accessCodeLockedUntilMillis = value; }
    public long getStartedAtMillis() { return startedAtMillis; }
    public void setStartedAtMillis(long value) { this.startedAtMillis = value; }
    public Long getUnlockRequestId() { return unlockRequestId; }
    public void setUnlockRequestId(Long value) { this.unlockRequestId = value; }
    public Long getUnlockRequestedAtMillis() { return unlockRequestedAtMillis; }
    public void setUnlockRequestedAtMillis(Long value) { this.unlockRequestedAtMillis = value; }

    public void clearReservation() {
        reservationAtMillis = null;
        reservationCustomerName = null;
        reservationCustomerPhone = null;
        failedReservationPhoneAttempts = 0;
        reservationPhoneLockedUntilMillis = 0;
    }

    public void clearTable() {
        status = "FREE";
        clearReservation();
        activeSessionId = null;
        accessCode = null;
        failedAccessCodeAttempts = 0;
        accessCodeLockedUntilMillis = 0;
        startedAtMillis = 0;
        unlockRequestId = null;
        unlockRequestedAtMillis = null;
    }
}
