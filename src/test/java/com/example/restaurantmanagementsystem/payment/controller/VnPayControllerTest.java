package com.example.restaurantmanagementsystem.payment.controller;

import com.example.restaurantmanagementsystem.payment.config.VnPayConfig;
import com.example.restaurantmanagementsystem.payment.dto.VnPayResponse;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService.CallbackResult;
import com.example.restaurantmanagementsystem.service.DiningTableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VnPayControllerTest {

    private VnPayPaymentService paymentService;
    private VnPayConfig config;
    private DiningTableService tableService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        paymentService = mock(VnPayPaymentService.class);
        config = mock(VnPayConfig.class);
        tableService = mock(DiningTableService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new VnPayController(paymentService, config, tableService)).build();
    }

    @Test
    void returnsPaymentConfigWithoutExposingSecrets() throws Exception {
        when(paymentService.getPaymentConfig()).thenReturn(Map.of(
                "vnpayConfigured", false,
                "methods", List.of()
        ));

        mockMvc.perform(get("/api/customer/payments/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vnpayConfigured").value(false))
                .andExpect(jsonPath("$.hashSecret").doesNotExist())
                .andExpect(jsonPath("$.tmnCode").doesNotExist());
    }

    @Test
    void rejectsHistoryWithInvalidTableAccessCode() throws Exception {
        when(tableService.verifyAccessCode(2, "sess-2", "000")).thenReturn(false);

        mockMvc.perform(get("/api/customer/payments/history")
                        .param("tableId", "2")
                        .param("sessionId", "sess-2")
                        .header("X-Table-Access-Code", "000"))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsTablePaymentHistoryForAuthorizedSession() throws Exception {
        when(tableService.verifyAccessCode(2, "sess-2", "456")).thenReturn(true);
        when(paymentService.getTablePaymentHistory(2, "sess-2", "ALL", "", "", ""))
                .thenReturn(List.of(Map.of("transactionRef", "TX123", "status", "PAID", "amountVnd", 55000)));

        mockMvc.perform(get("/api/customer/payments/history")
                        .param("tableId", "2")
                        .param("sessionId", "sess-2")
                        .header("X-Table-Access-Code", "456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].transactionRef").value("TX123"))
                .andExpect(jsonPath("$[0].status").value("PAID"));
    }

    @Test
    void redirectsCancelledPaymentToResultPage() throws Exception {
        when(paymentService.processCallback(anyMap()))
                .thenReturn(new CallbackResult(true, true, true, "00", "Confirm Success", "TX999", "24"));
        when(paymentService.getStatus("TX999"))
                .thenReturn(new VnPayResponse("TX999", 60000L, "FAILED", "Cancelled", null, List.of("ORD-1"), 3, "sess-3"));

        mockMvc.perform(get("/api/payments/vnpay/return")
                        .param("vnp_TxnRef", "TX999")
                        .param("vnp_ResponseCode", "24"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/thanhtoanthanhcong.html?result=cancelled&transactionRef=TX999&code=24&tableId=3&sessionId=sess-3"));
    }

    @Test
    void redirectsPendingPaymentToResultPage() throws Exception {
        when(paymentService.processCallback(anyMap()))
                .thenReturn(new CallbackResult(true, false, false, "02", "Pending", "TX777", ""));
        when(paymentService.getStatus("TX777"))
                .thenReturn(new VnPayResponse("TX777", 80000L, "PENDING", "Pending", null, List.of("ORD-2"), 5, "sess-5"));

        mockMvc.perform(get("/api/payments/vnpay/return")
                        .param("vnp_TxnRef", "TX777"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/thanhtoanthanhcong.html?result=pending&transactionRef=TX777&tableId=5&sessionId=sess-5"));
    }

    @Test
    void redirectsPaidPaymentToResultPage() throws Exception {
        when(paymentService.processCallback(anyMap()))
                .thenReturn(new CallbackResult(true, true, false, "00", "Confirm Success", "TX888", "00"));
        when(paymentService.getStatus("TX888"))
                .thenReturn(new VnPayResponse("TX888", 120000L, "PAID", "Paid", null, List.of("ORD-3"), 1, "sess-1"));

        mockMvc.perform(get("/api/payments/vnpay/return")
                        .param("vnp_TxnRef", "TX888")
                        .param("vnp_ResponseCode", "00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/thanhtoanthanhcong.html?result=paid&transactionRef=TX888&code=00&tableId=1&sessionId=sess-1"));
    }
}
