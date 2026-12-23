package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.repository.PaymentTransactionRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/admin/revenue")
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class AdminRevenueApiController {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final PaymentTransactionRepository paymentTransactions;

    public AdminRevenueApiController(PaymentTransactionRepository paymentTransactions) {
        this.paymentTransactions = paymentTransactions;
    }

    @GetMapping("/monthly")
    public MonthlyRevenue monthlyRevenue() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDate firstDay = today.withDayOfMonth(1);
        OffsetDateTime start = firstDay.atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();
        OffsetDateTime end = firstDay.plusMonths(1).atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();

        return new MonthlyRevenue(
                today.getYear(),
                today.getMonthValue(),
                paymentTransactions.sumAmountVndForPeriod(start, end),
                paymentTransactions.countByPaidAtGreaterThanEqualAndPaidAtLessThan(start, end)
        );
    }

    public record MonthlyRevenue(int year, int month, long amountVnd, long transactionCount) {
    }
}
