package com.example.restaurantmanagementsystem.payment.service;

import com.example.restaurantmanagementsystem.payment.config.VnPayConfig;
import com.example.restaurantmanagementsystem.payment.dto.VnPayResponse;
import com.example.restaurantmanagementsystem.entity.PaymentTransactionEntity;
import com.example.restaurantmanagementsystem.repository.PaymentTransactionRepository;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class VnPayPaymentService {

    private final VnPayService vnPayService;
    private final VnPayConfig config;
    private final KitchenService kitchenService;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final Map<String, PaymentTransaction> transactions = new ConcurrentHashMap<>();
    private final Set<String> reservedOrderIds = new HashSet<>();

    public VnPayPaymentService(
            VnPayService vnPayService,
            VnPayConfig config,
            KitchenService kitchenService,
            PaymentTransactionRepository paymentTransactionRepository
    ) {
        this.vnPayService = vnPayService;
        this.config = config;
        this.kitchenService = kitchenService;
        this.paymentTransactionRepository = paymentTransactionRepository;
    }

    public synchronized VnPayResponse createPayment(List<String> orderIds, String ipAddress) {
        return createPayment(orderIds, null, null, ipAddress);
    }

    public synchronized VnPayResponse createPayment(
            List<String> orderIds,
            Integer tableId,
            String tableSessionId,
            String ipAddress
    ) {
        expirePendingTransactions();
        KitchenService.CustomerPaymentQuote quote = kitchenService.prepareCustomerPayment(
                orderIds, tableId, tableSessionId);
        if (quote.orderIds().stream().anyMatch(reservedOrderIds::contains)) {
            throw new IllegalStateException("Đơn hàng đang có giao dịch thanh toán chờ xử lý.");
        }

        String transactionRef = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        String paymentUrl = vnPayService.createPaymentUrl(
            quote.amountVnd(),
            "Thanh toan don hang " + transactionRef,
            ipAddress,
            transactionRef
        );

        PaymentTransaction transaction = new PaymentTransaction(
            transactionRef,
            quote.amountVnd(),
            quote.orderIds(),
            tableId,
            tableSessionId
        );
        transactions.put(transactionRef, transaction);
        reservedOrderIds.addAll(quote.orderIds());
        return toResponse(transaction, paymentUrl);
    }

    public synchronized VnPayResponse getStatus(String transactionRef) {
        expirePendingTransactions();
        PaymentTransaction transaction = transactions.get(transactionRef);
        if (transaction == null) {
            PaymentTransactionEntity persisted = paymentTransactionRepository.findById(transactionRef)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy giao dịch thanh toán."));
            return new VnPayResponse(
                    persisted.getTransactionRef(),
                    persisted.getAmountVnd(),
                    PaymentStatus.PAID.name(),
                    "Thanh toán thành công.",
                    null,
                    List.of(),
                    persisted.getTableId(),
                    persisted.getTableSessionId(),
                    persisted.getVnpTransactionNo(),
                    persisted.getPaidAt()
            );
        }
        return toResponse(transaction, null);
    }

    public synchronized boolean hasPendingTransactions() {
        expirePendingTransactions();
        return transactions.values().stream().anyMatch(transaction -> transaction.status == PaymentStatus.PENDING);
    }

    public synchronized CallbackResult processCallback(Map<String, String> params) {
        if (!vnPayService.verifySignature(params)) {
            return new CallbackResult(false, false, "97", "Invalid signature", null);
        }

        if (!config.getTmnCode().equals(params.get("vnp_TmnCode"))) {
            return new CallbackResult(false, false, "99", "Merchant code mismatch", null);
        }

        String transactionRef = params.get("vnp_TxnRef");
        if (transactionRef == null || transactionRef.isBlank()) {
            return new CallbackResult(true, false, "01", "Transaction reference missing", null);
        }
        PaymentTransaction transaction = transactions.get(transactionRef);
        if (transaction == null) {
            return new CallbackResult(true, false, "01", "Transaction not found", transactionRef);
        }

        long receivedAmount;
        try {
            receivedAmount = Long.parseLong(params.getOrDefault("vnp_Amount", ""));
        } catch (NumberFormatException exception) {
            return new CallbackResult(true, false, "99", "Invalid amount", transactionRef);
        }
        if (receivedAmount != Math.multiplyExact(transaction.amountVnd, 100L)) {
            return new CallbackResult(true, false, "99", "Amount mismatch", transactionRef);
        }

        if (transaction.callbackProcessed) {
            return new CallbackResult(true, false, "02", "Already processed", transactionRef);
        }

        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        transaction.vnpTransactionNo = params.get("vnp_TransactionNo");
        if ("00".equals(responseCode) && "00".equals(transactionStatus)) {
            transaction.paidAt = OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
            paymentTransactionRepository.save(new PaymentTransactionEntity(
                    transaction.transactionRef,
                    transaction.amountVnd,
                    transaction.vnpTransactionNo,
                    transaction.tableId,
                    transaction.tableSessionId,
                    transaction.paidAt
            ));
            if (transaction.tableId != null && transaction.tableSessionId != null) {
                kitchenService.markCustomerOrdersPaidAndReleaseTable(
                        transaction.orderIds, transaction.tableId, transaction.tableSessionId);
            } else {
                kitchenService.markCustomerOrdersPaid(transaction.orderIds);
            }
            transaction.status = PaymentStatus.PAID;
        } else {
            transaction.status = PaymentStatus.FAILED;
        }
        transaction.callbackProcessed = true;
        reservedOrderIds.removeAll(transaction.orderIds);
        return new CallbackResult(true, true, "00", "Confirm Success", transactionRef);
    }

    private void expirePendingTransactions() {
        Instant now = Instant.now();
        transactions.values().stream()
            .filter(transaction -> transaction.status == PaymentStatus.PENDING
                && now.isAfter(transaction.expiresAt))
            .forEach(transaction -> {
                transaction.status = PaymentStatus.FAILED;
                transaction.callbackProcessed = true;
                reservedOrderIds.removeAll(transaction.orderIds);
            });
    }

    private VnPayResponse toResponse(PaymentTransaction transaction, String paymentUrl) {
        String statusMessage = switch (transaction.status) {
            case PENDING -> "Đang chờ VNPay xác nhận giao dịch.";
            case PAID -> "Thanh toán thành công.";
            case FAILED -> "Giao dịch chưa thành công. Bạn có thể thử thanh toán lại.";
        };
        return new VnPayResponse(
            transaction.transactionRef,
            transaction.amountVnd,
            transaction.status.name(),
            statusMessage,
            paymentUrl,
            transaction.orderIds,
            transaction.tableId,
            transaction.tableSessionId,
            transaction.vnpTransactionNo,
            transaction.paidAt
        );
    }

    private enum PaymentStatus {
        PENDING,
        PAID,
        FAILED
    }

    private static final class PaymentTransaction {
        private final String transactionRef;
        private final long amountVnd;
        private final List<String> orderIds;
        private final Integer tableId;
        private final String tableSessionId;
        private final Instant expiresAt = Instant.now().plus(Duration.ofMinutes(17));
        private volatile PaymentStatus status = PaymentStatus.PENDING;
        private volatile String vnpTransactionNo;
        private volatile OffsetDateTime paidAt;
        private volatile boolean callbackProcessed;

        private PaymentTransaction(
                String transactionRef,
                long amountVnd,
                List<String> orderIds,
                Integer tableId,
                String tableSessionId
        ) {
            this.transactionRef = transactionRef;
            this.amountVnd = amountVnd;
            this.orderIds = List.copyOf(orderIds);
            this.tableId = tableId;
            this.tableSessionId = tableSessionId;
        }
    }

    public record CallbackResult(
            boolean validSignature,
            boolean processed,
            String responseCode,
            String message,
            String transactionRef
    ) {
    }
}
