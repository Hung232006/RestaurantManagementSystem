package com.example.restaurantmanagementsystem.payment.controller;

import com.example.restaurantmanagementsystem.payment.config.VnPayConfig;
import com.example.restaurantmanagementsystem.payment.dto.VnPayCreateRequest;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService.CallbackResult;
import com.example.restaurantmanagementsystem.payment.dto.VnPayResponse;
import com.example.restaurantmanagementsystem.service.DiningTableService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api")
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class VnPayController {

    private final VnPayPaymentService paymentService;
    private final VnPayConfig config;
    private final DiningTableService diningTableService;

    public VnPayController(
            VnPayPaymentService paymentService,
            VnPayConfig config,
            DiningTableService diningTableService
    ) {
        this.paymentService = paymentService;
        this.config = config;
        this.diningTableService = diningTableService;
    }

    @PostMapping("/customer/payments/vnpay")
    public ResponseEntity<?> createPayment(
            @RequestBody VnPayCreateRequest request,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode,
            HttpServletRequest httpRequest
    ) {
        if (!config.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(message("Chưa cấu hình thông tin kết nối VNPay trên máy chủ."));
        }
        if (request == null || request.tableId() == null || request.tableSessionId() == null
                || request.tableSessionId().isBlank()) {
            return ResponseEntity.badRequest().body(message("Thanh toán phải thuộc hóa đơn của một bàn đang sử dụng."));
        }
        if (!diningTableService.verifyAccessCode(request.tableId(), request.tableSessionId(), accessCode)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(message("Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
        }
        try {
            VnPayResponse payment = paymentService.createPayment(
                    request == null ? null : request.orderIds(),
                    request == null ? null : request.tableId(),
                    request == null ? null : request.tableSessionId(),
                    httpRequest.getRemoteAddr());
            return ResponseEntity.ok(payment);
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(message(exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(message(exception.getMessage()));
        }
    }

    @GetMapping("/customer/payments/config")
    public Map<String, Object> paymentConfig() {
        return paymentService.getPaymentConfig();
    }

    @GetMapping("/customer/payments/history")
    public ResponseEntity<?> tablePaymentHistory(
            @RequestParam Integer tableId,
            @RequestParam String sessionId,
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "") String fromDate,
            @RequestParam(required = false, defaultValue = "") String toDate,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        if (tableId == null || sessionId == null || sessionId.isBlank()) {
            return ResponseEntity.badRequest().body(message("Thiếu thông tin phiên bàn."));
        }
        if (!diningTableService.verifyAccessCode(tableId, sessionId, accessCode)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(message("Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
        }
        return ResponseEntity.ok(paymentService.getTablePaymentHistory(
                tableId, sessionId, status, q, fromDate, toDate));
    }

    @GetMapping("/customer/payments/vnpay/{transactionRef}")
    public ResponseEntity<?> paymentStatus(@PathVariable String transactionRef) {
        try {
            return ResponseEntity.ok(paymentService.getStatus(transactionRef));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(message(exception.getMessage()));
        }
    }

    @GetMapping("/payments/vnpay/return")
    public RedirectView paymentReturn(@RequestParam Map<String, String> params) {
        CallbackResult result = paymentService.processCallback(params);
        String status = "invalid";
        String transactionRef = result.transactionRef();
        String vnpCode = params.getOrDefault("vnp_ResponseCode", "");
        VnPayResponse payment = null;
        if (result.validSignature() && transactionRef != null) {
            try {
                payment = paymentService.getStatus(transactionRef);
                if ("PAID".equals(payment.status())) {
                    status = "paid";
                } else if ("PENDING".equals(payment.status())) {
                    status = "pending";
                } else if (result.cancelled() || "24".equals(vnpCode)) {
                    status = "cancelled";
                } else {
                    status = "failed";
                }
            } catch (IllegalArgumentException ignored) {
                status = "invalid";
            }
        }
        StringBuilder target = new StringBuilder("/thanhtoanthanhcong.html?result=").append(status);
        if (transactionRef != null && !transactionRef.isBlank()) {
            target.append("&transactionRef=").append(URLEncoder.encode(transactionRef, StandardCharsets.UTF_8));
        }
        if (!vnpCode.isBlank() && vnpCode.matches("[A-Za-z0-9]{1,8}")) {
            target.append("&code=").append(URLEncoder.encode(vnpCode, StandardCharsets.UTF_8));
        }
        if (payment != null && payment.tableId() != null && payment.tableSessionId() != null) {
            target.append("&tableId=").append(payment.tableId())
                    .append("&sessionId=").append(URLEncoder.encode(payment.tableSessionId(), StandardCharsets.UTF_8));
        }
        return new RedirectView(target.toString(), true);
    }

    @GetMapping("/payments/vnpay/ipn")
    public ResponseEntity<Map<String, String>> paymentIpn(@RequestParam Map<String, String> params) {
        CallbackResult result = paymentService.processCallback(params);
        String responseCode = result.validSignature() ? result.responseCode() : "97";
        String responseMessage = result.validSignature() ? result.message() : "Invalid signature";
        return ResponseEntity.ok(Map.of("RspCode", responseCode, "Message", responseMessage));
    }

    private Map<String, String> message(String message) {
        return Map.of("message", message == null ? "Yêu cầu thanh toán không hợp lệ." : message);
    }
}
