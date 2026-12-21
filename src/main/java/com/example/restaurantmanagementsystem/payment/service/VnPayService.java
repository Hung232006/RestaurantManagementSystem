package com.example.restaurantmanagementsystem.payment.service;

import com.example.restaurantmanagementsystem.payment.config.VnPayConfig;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

@Service
public class VnPayService {

    private static final DateTimeFormatter VNPAY_DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VNPAY_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final VnPayConfig config;

    public VnPayService(VnPayConfig config) {
        this.config = config;
    }

    public String createPaymentUrl(long amountVnd, String orderInfo, String ipAddress, String transactionRef) {
        if (!config.isConfigured()) {
            throw new IllegalStateException(
                "Vui lòng cấu hình VNPAY_TMN_CODE, VNPAY_HASH_SECRET và VNPAY_RETURN_URL hợp lệ."
            );
        }
        if (amountVnd < 1 || amountVnd > Long.MAX_VALUE / 100) {
            throw new IllegalArgumentException("Số tiền thanh toán không hợp lệ.");
        }

        ZonedDateTime now = ZonedDateTime.now(VNPAY_ZONE);
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", config.getTmnCode());
        params.put("vnp_Amount", String.valueOf(Math.multiplyExact(amountVnd, 100L)));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", transactionRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", config.getReturnUrl());
        params.put("vnp_IpAddr", normalizeIpAddress(ipAddress));
        params.put("vnp_CreateDate", VNPAY_DATE.format(now));
        params.put("vnp_ExpireDate", VNPAY_DATE.format(now.plusMinutes(15)));

        String signedData = buildQuery(params);
        String secureHash = hmacSha512(config.getHashSecret(), signedData);
        String separator = config.getPaymentUrl().contains("?") ? "&" : "?";
        return config.getPaymentUrl() + separator + signedData + "&vnp_SecureHash=" + secureHash;
    }

    public boolean verifySignature(Map<String, String> params) {
        if (params == null || !config.isConfigured()) return false;
        String receivedHash = params.get("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) return false;

        Map<String, String> signedParams = new TreeMap<>();
        params.forEach((key, value) -> {
            if (key != null && value != null && !key.equals("vnp_SecureHash")
                    && !key.equals("vnp_SecureHashType")) {
                signedParams.put(key, value);
            }
        });
        byte[] expected = hmacSha512(config.getHashSecret(), buildQuery(signedParams))
            .getBytes(StandardCharsets.US_ASCII);
        byte[] received = receivedHash.toLowerCase().getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, received);
    }

    private String buildQuery(Map<String, String> params) {
        return params.entrySet().stream()
            .filter(entry -> entry.getValue() != null && !entry.getValue().isEmpty())
            .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
            .reduce((left, right) -> left + "&" + right)
            .orElse("");
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String hmacSha512(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format("%02x", value & 0xff));
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Không thể tạo chữ ký thanh toán VNPay.", exception);
        }
    }

    private String normalizeIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) return "127.0.0.1";
        String normalized = ipAddress.trim();
        if (normalized.length() > 45 || normalized.contains(",") || normalized.contains(" ")) {
            return "127.0.0.1";
        }
        return normalized;
    }
}
