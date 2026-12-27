package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import com.example.restaurantmanagementsystem.service.DiningTableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerOrderApiControllerTest {

    private CustomerOrderService customerOrderService;
    private DiningTableService diningTableService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        customerOrderService = mock(CustomerOrderService.class);
        diningTableService = mock(DiningTableService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new CustomerOrderApiController(customerOrderService, diningTableService)).build();
    }

    @Test
    void startsCookingForTableWithValidAccessCode() throws Exception {
        when(diningTableService.verifyAccessCode(4, "session-4", "123")).thenReturn(true);
        when(customerOrderService.startTableInvoice(4, "session-4")).thenReturn(true);

        mockMvc.perform(post("/api/customer/orders/start-cooking")
                        .header("X-Table-Access-Code", "123")
                        .contentType("application/json")
                        .content("{\"tableId\":4,\"tableSessionId\":\"session-4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.started").value(true));

        verify(customerOrderService).startTableInvoice(4, "session-4");
    }

    @Test
    void rejectsStartingCookingWithInvalidTableAccessCode() throws Exception {
        when(diningTableService.verifyAccessCode(4, "session-4", "999")).thenReturn(false);

        mockMvc.perform(post("/api/customer/orders/start-cooking")
                        .header("X-Table-Access-Code", "999")
                        .contentType("application/json")
                        .content("{\"tableId\":4,\"tableSessionId\":\"session-4\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TABLE_SESSION_EXPIRED"));
    }

    @Test
    void reportsWhenTableInvoiceHasNoWaitingItems() throws Exception {
        when(diningTableService.verifyAccessCode(4, "session-4", "123")).thenReturn(true);
        when(customerOrderService.startTableInvoice(4, "session-4")).thenReturn(false);

        mockMvc.perform(post("/api/customer/orders/start-cooking")
                        .header("X-Table-Access-Code", "123")
                        .contentType("application/json")
                        .content("{\"tableId\":4,\"tableSessionId\":\"session-4\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());
    }
}
