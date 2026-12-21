package com.example.restaurantmanagementsystem.payment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;

@Component
public class VnPayConfig {

    private final String tmnCode;
    private final String hashSecret;
    private final String paymentUrl;
    private final String returnUrl;

    public VnPayConfig(
            @Value("${vnpay.tmn-code:}") String tmnCode,
            @Value("${vnpay.hash-secret:}") String hashSecret,
            @Value("${vnpay.payment-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String paymentUrl,
            @Value("${vnpay.return-url:}") String returnUrl
    ) {
        this.tmnCode = tmnCode == null ? "" : tmnCode.trim();
        this.hashSecret = hashSecret == null ? "" : hashSecret.trim();
        this.paymentUrl = paymentUrl == null ? "" : paymentUrl.trim();
        this.returnUrl = returnUrl == null ? "" : returnUrl.trim();
    }

    public String getTmnCode() {
        return tmnCode;
    }

    public String getHashSecret() {
        return hashSecret;
    }

    public String getPaymentUrl() {
        return paymentUrl;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public boolean isConfigured() {
        return !tmnCode.isBlank() && !hashSecret.isBlank()
            && isHttpUrl(paymentUrl) && isHttpUrl(returnUrl);
    }

    private boolean isHttpUrl(String value) {
        if (value == null || value.isBlank()
                || value.toUpperCase(Locale.ROOT).contains("YOUR-WEB-SERVICE")) return false;
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            return uri.isAbsolute() && uri.getHost() != null
                && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
