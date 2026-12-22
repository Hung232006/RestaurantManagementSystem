package com.example.restaurantmanagementsystem.service;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class DiningTableService {

    public static final int TABLE_COUNT = 10;
    private static final long RESERVATION_GRACE_MILLIS = 10_000L;
    private static final long ACCESS_CODE_LOCKOUT_MILLIS = 30_000L;
    private static final int MAX_ACCESS_CODE_FAILURES = 5;
    private static final SecureRandom ACCESS_CODE_RANDOM = new SecureRandom();
    private static final DateTimeFormatter VIETNAM_TIME = DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private final List<DiningTable> tables = new ArrayList<>();
    private long nextUnlockRequestId = 1;

    public DiningTableService() {
        for (int id = 1; id <= TABLE_COUNT; id++) tables.add(new DiningTable(id));
    }

    public synchronized List<Map<String, Object>> getTables() {
        expireReservations(Instant.now().toEpochMilli());
        return tables.stream().map(this::toMap).toList();
    }

    public synchronized Map<String, Object> startUse(int tableId, String customerPhone) {
        DiningTable table = getTable(tableId);
        long now = Instant.now().toEpochMilli();
        expireReservations(now);

        if (table.status == TableStatus.IN_USE) {
            throw new IllegalStateException("Bàn " + tableId + " đang được sử dụng.");
        }
        if (table.status == TableStatus.RESERVED) {
            if (now < table.reservationAtMillis) {
                throw new IllegalStateException("Bàn " + tableId + " được đặt lúc "
                        + VIETNAM_TIME.format(Instant.ofEpochMilli(table.reservationAtMillis)) + ".");
            }
            verifyReservationPhone(table, customerPhone, now);
        }

        table.status = TableStatus.IN_USE;
        table.activeSessionId = UUID.randomUUID().toString();
        table.accessCode = String.format(Locale.ROOT, "%03d", ACCESS_CODE_RANDOM.nextInt(1_000));
        table.failedAccessCodeAttempts = 0;
        table.accessCodeLockedUntilMillis = 0;
        table.startedAtMillis = now;
        clearReservation(table);
        table.unlockRequestId = null;
        table.unlockRequestedAtMillis = null;
        Map<String, Object> result = toMap(table);
        result.put("accessCode", table.accessCode);
        return result;
    }

    public synchronized Map<String, Object> reserve(
            int tableId,
            long appointmentAtMillis,
            String customerName,
            String customerPhone
    ) {
        DiningTable table = getTable(tableId);
        long now = Instant.now().toEpochMilli();
        expireReservations(now);
        if (table.status != TableStatus.FREE) {
            throw new IllegalStateException("Bàn " + tableId + " đang bận và không thể đặt.");
        }
        if (appointmentAtMillis <= now) {
            throw new IllegalArgumentException("Giờ đặt bàn phải ở trong tương lai.");
        }
        if (appointmentAtMillis > now + 365L * 24 * 60 * 60 * 1_000) {
            throw new IllegalArgumentException("Chỉ có thể đặt bàn trong vòng 365 ngày tới.");
        }
        if (customerName == null || customerName.isBlank() || customerName.trim().length() > 100) {
            throw new IllegalArgumentException("Vui lòng nhập tên khách (tối đa 100 ký tự).");
        }
        String normalizedPhone = normalizeVietnamesePhone(customerPhone);
        table.status = TableStatus.RESERVED;
        table.reservationAtMillis = appointmentAtMillis;
        table.reservationCustomerName = customerName.trim();
        table.reservationCustomerPhone = normalizedPhone;
        table.failedReservationPhoneAttempts = 0;
        table.reservationPhoneLockedUntilMillis = 0;
        table.unlockRequestId = null;
        table.unlockRequestedAtMillis = null;
        return toMap(table);
    }

    public synchronized Map<String, Object> requestUnlock(int tableId) {
        DiningTable table = getTable(tableId);
        expireReservations(Instant.now().toEpochMilli());
        if (table.status == TableStatus.FREE) {
            throw new IllegalStateException("Bàn " + tableId + " đang trống và có thể sử dụng.");
        }
        if (table.unlockRequestId == null) {
            table.unlockRequestId = nextUnlockRequestId++;
            table.unlockRequestedAtMillis = Instant.now().toEpochMilli();
        }
        return Map.of(
                "requestId", table.unlockRequestId,
                "tableId", table.id,
                "requestedAtMillis", table.unlockRequestedAtMillis
        );
    }

    public synchronized List<Map<String, Object>> getUnlockRequests() {
        expireReservations(Instant.now().toEpochMilli());
        return tables.stream()
                .filter(table -> table.unlockRequestId != null)
                .map(table -> Map.<String, Object>of(
                        "requestId", table.unlockRequestId,
                        "tableId", table.id,
                        "status", table.status.name(),
                        "requestedAtMillis", table.unlockRequestedAtMillis
                ))
                .toList();
    }

    public synchronized String approveUnlock(int tableId, long requestId) {
        DiningTable table = getTable(tableId);
        if (table.unlockRequestId == null || table.unlockRequestId != requestId) {
            throw new IllegalArgumentException("Yêu cầu mở bàn không còn tồn tại.");
        }
        String releasedSessionId = table.activeSessionId;
        clearTable(table);
        return releasedSessionId;
    }

    public synchronized boolean isActiveSession(int tableId, String sessionId) {
        expireReservations(Instant.now().toEpochMilli());
        if (sessionId == null || sessionId.isBlank()) return false;
        DiningTable table = getTable(tableId);
        return table.status == TableStatus.IN_USE && sessionId.equals(table.activeSessionId);
    }

    public synchronized boolean verifyAccessCode(int tableId, String sessionId, String accessCode) {
        return verifyAccessCodeForEntry(tableId, sessionId, accessCode) != null;
    }

    public synchronized String verifyAccessCodeForEntry(int tableId, String sessionId, String accessCode) {
        expireReservations(Instant.now().toEpochMilli());
        DiningTable table = getTable(tableId);
        long now = Instant.now().toEpochMilli();
        if (table.status != TableStatus.IN_USE
                || sessionId != null && !Objects.equals(table.activeSessionId, sessionId)) return null;
        if (now < table.accessCodeLockedUntilMillis) return null;
        if (accessCode != null && accessCode.equals(table.accessCode)) {
            table.failedAccessCodeAttempts = 0;
            table.accessCodeLockedUntilMillis = 0;
            return table.activeSessionId;
        }
        table.failedAccessCodeAttempts++;
        if (table.failedAccessCodeAttempts >= MAX_ACCESS_CODE_FAILURES) {
            table.failedAccessCodeAttempts = 0;
            table.accessCodeLockedUntilMillis = now + ACCESS_CODE_LOCKOUT_MILLIS;
        }
        return null;
    }

    public synchronized String getActiveSessionId(int tableId) {
        DiningTable table = getTable(tableId);
        return table.status == TableStatus.IN_USE ? table.activeSessionId : null;
    }

    public synchronized boolean releasePaidSession(int tableId, String sessionId) {
        expireReservations(Instant.now().toEpochMilli());
        DiningTable table = getTable(tableId);
        if (table.status != TableStatus.IN_USE || !Objects.equals(table.activeSessionId, sessionId)) {
            return false;
        }
        clearTable(table);
        return true;
    }

    public synchronized void resetAll() {
        for (DiningTable table : tables) clearTable(table);
        nextUnlockRequestId = 1;
    }

    private DiningTable getTable(int tableId) {
        if (tableId < 1 || tableId > TABLE_COUNT) {
            throw new IllegalArgumentException("Số bàn phải nằm trong khoảng 1 đến " + TABLE_COUNT + ".");
        }
        return tables.get(tableId - 1);
    }

    private void expireReservations(long now) {
        for (DiningTable table : tables) {
            if (table.status == TableStatus.RESERVED
                    && now > table.reservationAtMillis + RESERVATION_GRACE_MILLIS) {
                clearTable(table);
            }
        }
    }

    private Map<String, Object> toMap(DiningTable table) {
        long now = Instant.now().toEpochMilli();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", table.id);
        result.put("status", table.status.name());
        result.put("reservationAtMillis", table.reservationAtMillis);
        result.put("startedAtMillis", table.startedAtMillis);
        result.put("elapsedSeconds", table.status == TableStatus.IN_USE
                ? Math.max(0, (now - table.startedAtMillis) / 1_000L) : 0);
        result.put("sessionId", table.activeSessionId);
        result.put("unlockRequestPending", table.unlockRequestId != null);
        return result;
    }

    private void clearReservation(DiningTable table) {
        table.reservationAtMillis = 0;
        table.reservationCustomerName = null;
        table.reservationCustomerPhone = null;
        table.failedReservationPhoneAttempts = 0;
        table.reservationPhoneLockedUntilMillis = 0;
    }

    private void verifyReservationPhone(DiningTable table, String customerPhone, long now) {
        if (now < table.reservationPhoneLockedUntilMillis) {
            throw new SecurityException("Đã nhập sai số điện thoại nhiều lần. Vui lòng thử lại sau 30 giây.");
        }
        String normalizedPhone;
        try {
            normalizedPhone = normalizeVietnamesePhone(customerPhone);
        } catch (IllegalArgumentException exception) {
            recordReservationPhoneFailure(table, now);
            throw new SecurityException("Số điện thoại không khớp với thông tin đặt bàn.");
        }
        if (!normalizedPhone.equals(table.reservationCustomerPhone)) {
            recordReservationPhoneFailure(table, now);
            throw new SecurityException("Số điện thoại không khớp với thông tin đặt bàn.");
        }
        table.failedReservationPhoneAttempts = 0;
        table.reservationPhoneLockedUntilMillis = 0;
    }

    private void recordReservationPhoneFailure(DiningTable table, long now) {
        table.failedReservationPhoneAttempts++;
        if (table.failedReservationPhoneAttempts >= MAX_ACCESS_CODE_FAILURES) {
            table.failedReservationPhoneAttempts = 0;
            table.reservationPhoneLockedUntilMillis = now + ACCESS_CODE_LOCKOUT_MILLIS;
        }
    }

    private String normalizeVietnamesePhone(String phone) {
        if (phone == null) {
            throw new IllegalArgumentException("Vui lòng nhập số điện thoại.");
        }
        String normalized = phone.trim().replaceAll("[\\s().-]", "");
        if (normalized.startsWith("+84")) normalized = "0" + normalized.substring(3);
        else if (normalized.startsWith("84")) normalized = "0" + normalized.substring(2);
        if (!normalized.matches("0\\d{9}")) {
            throw new IllegalArgumentException("Số điện thoại phải có 10 chữ số ở Việt Nam.");
        }
        return normalized;
    }

    private void clearTable(DiningTable table) {
        table.status = TableStatus.FREE;
        clearReservation(table);
        table.activeSessionId = null;
        table.accessCode = null;
        table.failedAccessCodeAttempts = 0;
        table.accessCodeLockedUntilMillis = 0;
        table.startedAtMillis = 0;
        table.unlockRequestId = null;
        table.unlockRequestedAtMillis = null;
    }

    private enum TableStatus {
        FREE,
        RESERVED,
        IN_USE
    }

    private static final class DiningTable {
        private final int id;
        private TableStatus status = TableStatus.FREE;
        private long reservationAtMillis;
        private String reservationCustomerName;
        private String reservationCustomerPhone;
        private int failedReservationPhoneAttempts;
        private long reservationPhoneLockedUntilMillis;
        private String activeSessionId;
        private String accessCode;
        private int failedAccessCodeAttempts;
        private long accessCodeLockedUntilMillis;
        private long startedAtMillis;
        private Long unlockRequestId;
        private Long unlockRequestedAtMillis;

        private DiningTable(int id) {
            this.id = id;
        }
    }
}
