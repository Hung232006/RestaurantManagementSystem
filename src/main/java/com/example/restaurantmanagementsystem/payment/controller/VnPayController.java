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
        VnPayResponse payment = null;
        if (result.validSignature() && transactionRef != null) {
            try {
                payment = paymentService.getStatus(transactionRef);
                status = "PAID".equals(payment.status()) ? "paid" : "failed";
            } catch (IllegalArgumentException ignored) {
                status = "invalid";
            }
        }
        String target;
        if ("paid".equals(status) && transactionRef != null) {
            target = "/thanhtoanthanhcong.html?transactionRef="
                    + URLEncoder.encode(transactionRef, StandardCharsets.UTF_8);
        } else {
            target = "/user.html?payment=" + status;
            if (transactionRef != null) {
                target += "&transactionRef=" + URLEncoder.encode(transactionRef, StandardCharsets.UTF_8);
            }
        }
        if (payment != null && payment.tableId() != null && payment.tableSessionId() != null) {
            target += (target.contains("?") ? "&" : "?") + "tableId=" + payment.tableId()
                    + "&sessionId=" + URLEncoder.encode(payment.tableSessionId(), StandardCharsets.UTF_8);
        }
        return new RedirectView(target, true);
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
