package com.example.restaurantmanagementsystem.payment.service;

import com.example.restaurantmanagementsystem.entity.PaymentOrderReservationEntity;
import com.example.restaurantmanagementsystem.entity.PaymentTransactionEntity;
import com.example.restaurantmanagementsystem.payment.config.VnPayConfig;
import com.example.restaurantmanagementsystem.payment.dto.VnPayResponse;
import com.example.restaurantmanagementsystem.repository.PaymentOrderReservationRepository;
import com.example.restaurantmanagementsystem.repository.PaymentTransactionRepository;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class VnPayPaymentService {

    private static final Duration PAYMENT_EXPIRY = Duration.ofMinutes(17);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final VnPayService vnPayService;
    private final VnPayConfig config;
    private final CustomerOrderService customerOrders;
    private final PaymentTransactionRepository paymentTransactions;
    private final PaymentOrderReservationRepository orderReservations;

    public VnPayPaymentService(
            VnPayService vnPayService,
            VnPayConfig config,
            CustomerOrderService customerOrders,
            PaymentTransactionRepository paymentTransactions,
            PaymentOrderReservationRepository orderReservations
    ) {
        this.vnPayService = vnPayService;
        this.config = config;
        this.customerOrders = customerOrders;
        this.paymentTransactions = paymentTransactions;
        this.orderReservations = orderReservations;
    }

    @Transactional
    public VnPayResponse createPayment(List<String> orderIds, String ipAddress) {
        return createPayment(orderIds, null, null, ipAddress);
    }

    @Transactional
    public VnPayResponse createPayment(
            List<String> orderIds,
            Integer tableId,
            String tableSessionId,
            String ipAddress
    ) {
        expirePendingTransactions();
        CustomerOrderService.PaymentQuote quote = customerOrders.prepareCustomerPayment(
                orderIds, tableId, tableSessionId);
        if (orderReservations.existsByOrderIdIn(quote.orderIds())) {
            throw new IllegalStateException("Đơn hàng đang có giao dịch thanh toán chờ xử lý.");
        }

        String transactionRef = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        OffsetDateTime expiresAt = OffsetDateTime.now(BUSINESS_ZONE).plus(PAYMENT_EXPIRY);
        String paymentUrl = vnPayService.createPaymentUrl(
                quote.amountVnd(),
                "Thanh toan don hang " + transactionRef,
                ipAddress,
                transactionRef);
        PaymentTransactionEntity transaction = paymentTransactions.saveAndFlush(new PaymentTransactionEntity(
                transactionRef,
                quote.amountVnd(),
                null,
                tableId,
                tableSessionId,
                null,
                "PENDING",
                String.join(",", quote.orderIds()),
                expiresAt,
                false));

        try {
            orderReservations.saveAllAndFlush(quote.orderIds().stream()
                    .map(orderId -> new PaymentOrderReservationEntity(orderId, transaction, expiresAt))
                    .toList());
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalStateException("Đơn hàng đang có giao dịch thanh toán chờ xử lý.");
        }
        return toResponse(transaction, paymentUrl);
    }

    @Transactional
    public VnPayResponse getStatus(String transactionRef) {
        expirePendingTransactions();
        PaymentTransactionEntity transaction = paymentTransactions.findById(transactionRef)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy giao dịch thanh toán."));
        return toResponse(transaction, null);
    }

    @Transactional
    public boolean hasPendingTransactions() {
        expirePendingTransactions();
        return paymentTransactions.existsByStatus("PENDING");
    }

    public Map<String, Object> getPaymentConfig() {
        boolean vnpayReady = config.isConfigured();
        List<Map<String, Object>> methods = new java.util.ArrayList<>();
        if (vnpayReady) {
            Map<String, Object> vnpay = new LinkedHashMap<>();
            vnpay.put("id", "VNPAY");
            vnpay.put("name", "VNPay");
            vnpay.put("description", "Thanh toán trực tuyến qua cổng VNPay (ATM nội địa, QR Banking, thẻ quốc tế).");
            vnpay.put("badge", "Khuyến nghị");
            vnpay.put("configured", true);
            methods.add(vnpay);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("vnpayConfigured", vnpayReady);
        response.put("methods", methods);
        return response;
    }

    @Transactional
    public List<Map<String, Object>> getTablePaymentHistory(
            int tableId,
            String tableSessionId,
            String statusFilter,
            String query,
            String fromDate,
            String toDate
    ) {
        expirePendingTransactions();
        String normStatus = statusFilter == null ? "ALL" : statusFilter.trim().toUpperCase(Locale.ROOT);
        String normQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        LocalDate from = parseDateOrNull(fromDate);
        LocalDate to = parseDateOrNull(toDate);

        return paymentTransactions.findAllByTableIdAndTableSessionId(tableId, tableSessionId).stream()
                .sorted(Comparator.comparing(
                        tx -> tx.getPaidAt() != null ? tx.getPaidAt() : tx.getExpiresAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .filter(tx -> "ALL".equals(normStatus) || normStatus.isEmpty() || normStatus.equals(tx.getStatus()))
                .filter(tx -> {
                    if (normQuery.isEmpty()) return true;
                    String ref = tx.getTransactionRef() == null ? "" : tx.getTransactionRef().toLowerCase(Locale.ROOT);
                    String vnp = tx.getVnpTransactionNo() == null ? "" : tx.getVnpTransactionNo().toLowerCase(Locale.ROOT);
                    String ord = tx.getOrderIds() == null ? "" : tx.getOrderIds().toLowerCase(Locale.ROOT);
                    return ref.contains(normQuery) || vnp.contains(normQuery) || ord.contains(normQuery);
                })
                .filter(tx -> {
                    OffsetDateTime refTime = tx.getPaidAt() != null ? tx.getPaidAt() : tx.getExpiresAt();
                    if (refTime == null) return from == null && to == null;
                    LocalDate date = refTime.atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
                    if (from != null && date.isBefore(from)) return false;
                    if (to != null && date.isAfter(to)) return false;
                    return true;
                })
                .map(tx -> {
                    List<String> ids = parseOrderIds(tx.getOrderIds());
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("transactionRef", tx.getTransactionRef());
                    row.put("vnpTransactionNo", tx.getVnpTransactionNo());
                    row.put("amountVnd", tx.getAmountVnd());
                    row.put("status", tx.getStatus());
                    row.put("paymentMethod", "VNPay");
                    row.put("tableId", tx.getTableId());
                    row.put("orderIds", ids);
                    row.put("orderCount", ids.size());
                    row.put("paidAt", tx.getPaidAt());
                    row.put("expiresAt", tx.getExpiresAt());
                    row.put("items", customerOrders.getOrderInvoiceItems(ids));
                    return row;
                })
                .toList();
    }

    @Transactional
    public CallbackResult processCallback(Map<String, String> params) {
        if (!vnPayService.verifySignature(params)) {
            return new CallbackResult(false, false, false, "97", "Invalid signature", null, null);
        }
        if (!config.getTmnCode().equals(params.get("vnp_TmnCode"))) {
            return new CallbackResult(true, false, false, "99", "Merchant code mismatch", null, null);
        }
        String transactionRef = params.get("vnp_TxnRef");
        if (transactionRef == null || transactionRef.isBlank()) {
            return new CallbackResult(true, false, false, "01", "Transaction reference missing", null, null);
        }

        expirePendingTransactions();
        PaymentTransactionEntity transaction = paymentTransactions.findForUpdate(transactionRef).orElse(null);
        if (transaction == null) {
            return new CallbackResult(true, false, false, "01", "Transaction not found", transactionRef, null);
        }
        long receivedAmount;
        try {
            receivedAmount = Long.parseLong(params.getOrDefault("vnp_Amount", ""));
            if (receivedAmount != Math.multiplyExact(transaction.getAmountVnd(), 100L)) {
                return new CallbackResult(true, false, false, "99", "Amount mismatch", transactionRef, null);
            }
        } catch (NumberFormatException | ArithmeticException exception) {
            return new CallbackResult(true, false, false, "99", "Invalid amount", transactionRef, null);
        }
        String vnpResponseCode = params.get("vnp_ResponseCode");
        boolean cancelled = "24".equals(vnpResponseCode);
        if (transaction.isCallbackProcessed()) {
            return new CallbackResult(true, false, cancelled, "02", "Already processed", transactionRef, vnpResponseCode);
        }

        transaction.setVnpTransactionNo(params.get("vnp_TransactionNo"));
        if ("00".equals(vnpResponseCode)
                && "00".equals(params.get("vnp_TransactionStatus"))) {
            List<String> orderIds = parseOrderIds(transaction.getOrderIds());
            if (transaction.getTableId() != null && transaction.getTableSessionId() != null) {
                customerOrders.markCustomerOrdersPaidAndReleaseTable(
                        orderIds, transaction.getTableId(), transaction.getTableSessionId());
            } else {
                customerOrders.markCustomerOrdersPaid(orderIds);
            }
            transaction.setPaidAt(OffsetDateTime.now(BUSINESS_ZONE));
            transaction.setStatus("PAID");
        } else {
            transaction.setStatus("FAILED");
        }
        transaction.setCallbackProcessed(true);
        orderReservations.deleteAllByTransaction_TransactionRef(transactionRef);
        return new CallbackResult(true, true, cancelled, "00", "Confirm Success", transactionRef, vnpResponseCode);
    }

    private LocalDate parseDateOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private void expirePendingTransactions() {
        OffsetDateTime now = OffsetDateTime.now(BUSINESS_ZONE);
        for (PaymentTransactionEntity transaction : paymentTransactions.findAllByStatusAndExpiresAtBefore("PENDING", now)) {
            transaction.setStatus("FAILED");
            transaction.setCallbackProcessed(true);
            orderReservations.deleteAllByTransaction_TransactionRef(transaction.getTransactionRef());
        }
        orderReservations.deleteAllByExpiresAtBefore(now);
    }

    private List<String> parseOrderIds(String storedOrderIds) {
        if (storedOrderIds == null || storedOrderIds.isBlank()) return List.of();
        return Arrays.stream(storedOrderIds.split(",")).filter(value -> !value.isBlank()).toList();
    }

    private VnPayResponse toResponse(PaymentTransactionEntity transaction, String paymentUrl) {
        List<String> orderIds = parseOrderIds(transaction.getOrderIds());
        String message = switch (transaction.getStatus()) {
            case "PENDING" -> "Đang chờ VNPay xác nhận giao dịch.";
            case "PAID" -> "Thanh toán thành công.";
            default -> "Giao dịch chưa thành công. Bạn có thể thử thanh toán lại.";
        };
        boolean canRetry = "FAILED".equals(transaction.getStatus());
        return new VnPayResponse(
                transaction.getTransactionRef(),
                transaction.getAmountVnd(),
                transaction.getStatus(),
                message,
                paymentUrl,
                orderIds,
                transaction.getTableId(),
                transaction.getTableSessionId(),
                transaction.getVnpTransactionNo(),
                transaction.getPaidAt(),
                transaction.getExpiresAt(),
                "VNPay",
                canRetry,
                customerOrders.getOrderInvoiceItems(orderIds));
    }

    public record CallbackResult(
            boolean validSignature,
            boolean processed,
            boolean cancelled,
            String responseCode,
            String message,
            String transactionRef,
            String vnpResponseCode
    ) {
        public CallbackResult(boolean validSignature, boolean processed, String responseCode, String message, String transactionRef) {
            this(validSignature, processed, false, responseCode, message, transactionRef, null);
        }
    }
}
