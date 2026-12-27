package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.DiningTableEntity;
import com.example.restaurantmanagementsystem.repository.DiningTableRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private final DiningTableRepository tables;

    public DiningTableService(DiningTableRepository tables) {
        this.tables = tables;
    }

    @Transactional
    public List<Map<String, Object>> getTables() {
        long now = Instant.now().toEpochMilli();
        List<Map<String, Object>> result = new ArrayList<>();
        for (DiningTableEntity snapshot : tables.findAllByOrderByIdAsc()) {
            DiningTableEntity table = expireIfNeeded(snapshot, now);
            expireReservation(table, now);
            result.add(toMap(table));
        }
        return result;
    }

    @Transactional
    public List<Map<String, Object>> getAdminTables() {
        long now = Instant.now().toEpochMilli();
        List<Map<String, Object>> result = new ArrayList<>();
        for (DiningTableEntity snapshot : tables.findAllByOrderByIdAsc()) {
            DiningTableEntity table = expireIfNeeded(snapshot, now);
            expireReservation(table, now);
            Map<String, Object> item = toMap(table);
            item.remove("sessionId");
            item.put("accessCode", "IN_USE".equals(table.getStatus()) ? table.getAccessCode() : null);
            item.put("reservationCustomerName", table.getReservationCustomerName());
            item.put("reservationCustomerPhone", table.getReservationCustomerPhone());
            item.put("unlockRequestId", table.getUnlockRequestId());
            item.put("unlockRequestedAtMillis", table.getUnlockRequestedAtMillis());
            result.add(item);
        }
        return result;
    }

    @Transactional
    public Map<String, Object> startUse(int tableId, String customerPhone) {
        DiningTableEntity table = getTableForUpdate(tableId);
        long now = Instant.now().toEpochMilli();
        expireReservation(table, now);

        if ("IN_USE".equals(table.getStatus())) {
            throw new IllegalStateException("Bàn " + tableId + " đang được sử dụng.");
        }
        if ("RESERVED".equals(table.getStatus())) {
            if (now < value(table.getReservationAtMillis())) {
                throw new IllegalStateException("Bàn " + tableId + " được đặt lúc "
                        + VIETNAM_TIME.format(Instant.ofEpochMilli(value(table.getReservationAtMillis()))) + ".");
            }
            verifyReservationPhone(table, customerPhone, now);
        }

        table.setStatus("IN_USE");
        table.setActiveSessionId(UUID.randomUUID().toString());
        table.setAccessCode(String.format(Locale.ROOT, "%03d", ACCESS_CODE_RANDOM.nextInt(1_000)));
        table.setFailedAccessCodeAttempts(0);
        table.setAccessCodeLockedUntilMillis(0);
        table.setStartedAtMillis(now);
        table.clearReservation();
        table.setUnlockRequestId(null);
        table.setUnlockRequestedAtMillis(null);
        Map<String, Object> result = toMap(table);
        result.put("accessCode", table.getAccessCode());
        return result;
    }

    @Transactional
    public Map<String, Object> reserve(
            int tableId,
            long appointmentAtMillis,
            String customerName,
            String customerPhone
    ) {
        DiningTableEntity table = getTableForUpdate(tableId);
        long now = Instant.now().toEpochMilli();
        expireReservation(table, now);
        if (!"FREE".equals(table.getStatus())) {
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
        table.setStatus("RESERVED");
        table.setReservationAtMillis(appointmentAtMillis);
        table.setReservationCustomerName(customerName.trim());
        table.setReservationCustomerPhone(normalizedPhone);
        table.setFailedReservationPhoneAttempts(0);
        table.setReservationPhoneLockedUntilMillis(0);
        table.setActiveSessionId(null);
        table.setUnlockRequestId(null);
        table.setUnlockRequestedAtMillis(null);
        return toMap(table);
    }

    @Transactional
    public Map<String, Object> requestUnlock(int tableId) {
        DiningTableEntity table = getTableForUpdate(tableId);
        expireReservation(table, Instant.now().toEpochMilli());
        if ("FREE".equals(table.getStatus())) {
            throw new IllegalStateException("Bàn " + tableId + " đang trống và có thể sử dụng.");
        }
        if (table.getUnlockRequestId() == null) {
            table.setUnlockRequestId(tables.nextUnlockRequestId());
            table.setUnlockRequestedAtMillis(Instant.now().toEpochMilli());
        }
        return Map.of(
                "requestId", table.getUnlockRequestId(),
                "tableId", table.getId(),
                "requestedAtMillis", table.getUnlockRequestedAtMillis()
        );
    }

    @Transactional
    public List<Map<String, Object>> getUnlockRequests() {
        long now = Instant.now().toEpochMilli();
        List<Map<String, Object>> requests = new ArrayList<>();
        for (DiningTableEntity snapshot : tables.findAllByOrderByIdAsc()) {
            DiningTableEntity table = expireIfNeeded(snapshot, now);
            expireReservation(table, now);
            if (table.getUnlockRequestId() != null) {
                requests.add(Map.of(
                        "requestId", table.getUnlockRequestId(),
                        "tableId", table.getId(),
                        "status", table.getStatus(),
                        "requestedAtMillis", table.getUnlockRequestedAtMillis()
                ));
            }
        }
        return requests;
    }

    @Transactional
    public String approveUnlock(int tableId, long requestId) {
        DiningTableEntity table = getTableForUpdate(tableId);
        if (table.getUnlockRequestId() == null || table.getUnlockRequestId() != requestId) {
            throw new IllegalArgumentException("Yêu cầu mở bàn không còn tồn tại.");
        }
        String releasedSessionId = table.getActiveSessionId();
        table.clearTable();
        return releasedSessionId;
    }

    @Transactional(readOnly = true)
    public boolean isActiveSession(int tableId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return false;
        DiningTableEntity table = getTable(tableId);
        return "IN_USE".equals(table.getStatus()) && sessionId.equals(table.getActiveSessionId());
    }

    @Transactional
    public boolean verifyAccessCode(int tableId, String sessionId, String accessCode) {
        return verifyAccessCodeForEntry(tableId, sessionId, accessCode) != null;
    }

    @Transactional
    public String verifyAccessCodeForEntry(int tableId, String sessionId, String accessCode) {
        DiningTableEntity table = getTableForUpdate(tableId);
        if (!"IN_USE".equals(table.getStatus())
                || sessionId != null && !Objects.equals(table.getActiveSessionId(), sessionId)) return null;
        long now = Instant.now().toEpochMilli();
        if (now < table.getAccessCodeLockedUntilMillis()) return null;
        if (accessCode != null && accessCode.equals(table.getAccessCode())) {
            table.setFailedAccessCodeAttempts(0);
            table.setAccessCodeLockedUntilMillis(0);
            return table.getActiveSessionId();
        }
        int failedAttempts = table.getFailedAccessCodeAttempts() + 1;
        if (failedAttempts >= MAX_ACCESS_CODE_FAILURES) {
            table.setFailedAccessCodeAttempts(0);
            table.setAccessCodeLockedUntilMillis(now + ACCESS_CODE_LOCKOUT_MILLIS);
        } else {
            table.setFailedAccessCodeAttempts(failedAttempts);
        }
        return null;
    }

    @Transactional(readOnly = true)
    public String getActiveSessionId(int tableId) {
        DiningTableEntity table = getTable(tableId);
        return "IN_USE".equals(table.getStatus()) ? table.getActiveSessionId() : null;
    }

    @Transactional
    public boolean releasePaidSession(int tableId, String sessionId) {
        DiningTableEntity table = getTableForUpdate(tableId);
        if (!"IN_USE".equals(table.getStatus()) || !Objects.equals(table.getActiveSessionId(), sessionId)) {
            return false;
        }
        table.clearTable();
        return true;
    }

    @Transactional
    public boolean releaseAdminSession(int tableId, String sessionId) {
        DiningTableEntity table = getTableForUpdate(tableId);
        if (!"IN_USE".equals(table.getStatus()) || !Objects.equals(table.getActiveSessionId(), sessionId)) {
            return false;
        }
        table.clearTable();
        return true;
    }

    @Transactional
    public void resetAll() {
        tables.findAllForUpdate().forEach(DiningTableEntity::clearTable);
    }

    private DiningTableEntity getTableForUpdate(int tableId) {
        validateTableId(tableId);
        return tables.findForUpdate(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bàn " + tableId + "."));
    }

    private DiningTableEntity getTable(int tableId) {
        validateTableId(tableId);
        return tables.findById(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bàn " + tableId + "."));
    }

    private void validateTableId(int tableId) {
        if (tableId < 1 || tableId > TABLE_COUNT) {
            throw new IllegalArgumentException("Số bàn phải nằm trong khoảng 1 đến " + TABLE_COUNT + ".");
        }
    }

    private void expireReservation(DiningTableEntity table, long now) {
        if ("RESERVED".equals(table.getStatus())
                && now > value(table.getReservationAtMillis()) + RESERVATION_GRACE_MILLIS) {
            table.clearTable();
        }
    }

    private DiningTableEntity expireIfNeeded(DiningTableEntity snapshot, long now) {
        if ("RESERVED".equals(snapshot.getStatus())
                && now > value(snapshot.getReservationAtMillis()) + RESERVATION_GRACE_MILLIS) {
            return getTableForUpdate(snapshot.getId());
        }
        return snapshot;
    }

    private Map<String, Object> toMap(DiningTableEntity table) {
        long now = Instant.now().toEpochMilli();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", table.getId());
        result.put("status", table.getStatus());
        result.put("reservationAtMillis", table.getReservationAtMillis());
        result.put("startedAtMillis", table.getStartedAtMillis());
        result.put("elapsedSeconds", "IN_USE".equals(table.getStatus())
                ? Math.max(0, (now - table.getStartedAtMillis()) / 1_000L) : 0);
        result.put("sessionId", table.getActiveSessionId());
        result.put("unlockRequestPending", table.getUnlockRequestId() != null);
        return result;
    }

    private void verifyReservationPhone(DiningTableEntity table, String customerPhone, long now) {
        if (now < table.getReservationPhoneLockedUntilMillis()) {
            throw new SecurityException("Đã nhập sai số điện thoại nhiều lần. Vui lòng thử lại sau 30 giây.");
        }
        String normalizedPhone;
        try {
            normalizedPhone = normalizeVietnamesePhone(customerPhone);
        } catch (IllegalArgumentException exception) {
            recordReservationPhoneFailure(table, now);
            throw new SecurityException("Số điện thoại không khớp với thông tin đặt bàn.");
        }
        if (!normalizedPhone.equals(table.getReservationCustomerPhone())) {
            recordReservationPhoneFailure(table, now);
            throw new SecurityException("Số điện thoại không khớp với thông tin đặt bàn.");
        }
        table.setFailedReservationPhoneAttempts(0);
        table.setReservationPhoneLockedUntilMillis(0);
    }

    private void recordReservationPhoneFailure(DiningTableEntity table, long now) {
        int failedAttempts = table.getFailedReservationPhoneAttempts() + 1;
        if (failedAttempts >= MAX_ACCESS_CODE_FAILURES) {
            table.setFailedReservationPhoneAttempts(0);
            table.setReservationPhoneLockedUntilMillis(now + ACCESS_CODE_LOCKOUT_MILLIS);
        } else {
            table.setFailedReservationPhoneAttempts(failedAttempts);
        }
    }

    private String normalizeVietnamesePhone(String phone) {
        if (phone == null) throw new IllegalArgumentException("Vui lòng nhập số điện thoại.");
        String normalized = phone.trim().replaceAll("[\\s().-]", "");
        if (normalized.startsWith("+84")) normalized = "0" + normalized.substring(3);
        else if (normalized.startsWith("84")) normalized = "0" + normalized.substring(2);
        if (!normalized.matches("0\\d{9}")) {
            throw new IllegalArgumentException("Số điện thoại phải có 10 chữ số ở Việt Nam.");
        }
        return normalized;
    }

    private long value(Long value) {
        return value == null ? 0L : value;
    }
}
