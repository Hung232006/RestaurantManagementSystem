package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KitchenApiControllerTest {

    private KitchenService kitchenService;
    private CustomerOrderService customerOrderService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        kitchenService = mock(KitchenService.class);
        customerOrderService = mock(CustomerOrderService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new KitchenApiController(
                    kitchenService, customerOrderService, mock(VnPayPaymentService.class)))
            .build();
    }

    @Test
    void returnsKitchenStatus() throws Exception {
        when(kitchenService.getStatus()).thenReturn(Map.of("state", "PREPARING", "chefCount", 3));

        mockMvc.perform(get("/api/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.state").value("PREPARING"))
            .andExpect(jsonPath("$.chefCount").value(3));
    }

    @Test
    void reportsWaitingCustomerOrdersAsPendingButNotCooking() throws Exception {
        when(kitchenService.getStatus()).thenReturn(Map.of(
                "state", "PREPARING", "isRunning", false, "chefCount", 3));
        when(customerOrderService.getKitchenItems()).thenReturn(List.of(Map.of(
                "id", "42", "name", "Phở bò", "status", "WAITING", "chefName", "Đầu bếp 1")));

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRunning").value(false))
                .andExpect(jsonPath("$.hasPendingOrders").value(true))
                .andExpect(jsonPath("$.isBusy").value(true))
                .andExpect(jsonPath("$.dishes.length()").value(1))
                .andExpect(jsonPath("$.dishes[0].id").value("42"))
                .andExpect(jsonPath("$.dishes[0].status").value("WAITING"));

        verify(customerOrderService, times(1)).getKitchenItems();
    }

    @Test
    void reportsCookingCustomerOrderAsRunning() throws Exception {
        when(kitchenService.getStatus()).thenReturn(Map.of(
                "state", "PREPARING", "isRunning", false, "chefCount", 3));
        when(customerOrderService.getKitchenItems()).thenReturn(List.of(Map.of(
                "id", "43", "name", "Bun cha", "status", "COOKING", "chefName", "Chef 1")));

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRunning").value(true))
                .andExpect(jsonPath("$.hasPendingOrders").value(false))
                .andExpect(jsonPath("$.isBusy").value(true));
    }

    @Test
    void mergesChefCookingLogsFromCustomerOrdersAndSimulation() throws Exception {
        when(kitchenService.getStatus()).thenReturn(Map.of(
            "state", "COMPLETED",
            "chefCount", 3,
            "logs", List.of(
                Map.of(
                    "chefName", "Đầu bếp 1",
                    "dishId", "1",
                    "dishName", "Phở Bò Tái Lăn",
                    "startTime", "10:00:00",
                    "endTime", "10:00:03",
                    "durationSeconds", 3,
                    "status", "DONE"
                ),
                Map.of(
                    "chefName", "Đầu bếp 2",
                    "dishId", "2",
                    "dishName", "Bún Chả Hà Nội",
                    "startTime", "10:00:01",
                    "endTime", "10:00:05",
                    "durationSeconds", 4,
                    "status", "DONE"
                )
            )
        ));
        when(customerOrderService.getKitchenLogs()).thenReturn(List.of(
            Map.of(
                "chefName", "Đầu bếp 3",
                "dishId", "10",
                "dishName", "Cơm Tấm Sườn Bì",
                "startTime", "10:01:00",
                "endTime", "10:01:02",
                "durationSeconds", 2,
                "status", "DONE"
            )
        ));

        mockMvc.perform(get("/api/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.logs.length()").value(3))
            .andExpect(jsonPath("$.logs[0].dishId").value("10"))
            .andExpect(jsonPath("$.logs[0].chefName").value("Đầu bếp 3"))
            .andExpect(jsonPath("$.logs[0].status").value("DONE"))
            .andExpect(jsonPath("$.logs[1].dishId").value("2"))
            .andExpect(jsonPath("$.logs[2].dishId").value("1"));
    }

    @Test
    void startsSimulationWithDefaultChefCount() throws Exception {
        when(kitchenService.startSimulation(3)).thenReturn(true);
        when(kitchenService.getStatus()).thenReturn(Map.of("isRunning", true, "chefCount", 3));

        mockMvc.perform(post("/api/start"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isRunning").value(true))
            .andExpect(jsonPath("$.chefCount").value(3));

        verify(kitchenService).startSimulation(3);
    }

    @Test
    void returnsBadRequestForInvalidChefCount() throws Exception {
        doThrow(new IllegalArgumentException("Số đầu bếp phải lớn hơn hoặc bằng 1."))
            .when(kitchenService).startSimulation(0);

        mockMvc.perform(post("/api/start").param("chefs", "0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void returnsConflictWhenSimulationIsAlreadyRunning() throws Exception {
        when(kitchenService.startSimulation(3)).thenReturn(false);

        mockMvc.perform(post("/api/start"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("Bếp đang chạy."));
    }

    @Test
    void returnsClearMessageWhenInvoiceHasNoWaitingItems() throws Exception {
        when(customerOrderService.startTableInvoice(4, "session-4")).thenReturn(false);

        mockMvc.perform(post("/api/admin/kitchen/start-invoice")
                        .contentType("application/json")
                        .content("{\"tableId\":4,\"tableSessionId\":\"session-4\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Hóa đơn này không còn món chờ nấu. Vui lòng tải lại trạng thái hóa đơn."));
    }

    @Test
    void rejectsMenuOutsideSupportedRange() throws Exception {
        doThrow(new IllegalArgumentException("Số món phải nằm trong khoảng 10 đến 20."))
            .when(kitchenService).generateMenu(9);

        mockMvc.perform(post("/api/menu").param("count", "9"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void generatesMenuWithDefaultCount() throws Exception {
        when(kitchenService.generateMenu(15)).thenReturn(Map.of("dishes", List.of()));

        mockMvc.perform(post("/api/menu"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.dishes").isArray());

        verify(kitchenService).generateMenu(15);
    }

    @Test
    void returnsConflictWhenMenuIsGeneratedWhileRunning() throws Exception {
        doThrow(new IllegalStateException("Không thể tạo thực đơn khi phiên nấu đang chạy."))
            .when(kitchenService).generateMenu(11);

        mockMvc.perform(post("/api/menu").param("count", "11"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("Không thể tạo thực đơn khi phiên nấu đang chạy."));
    }

    @Test
    void returnsComparisonResults() throws Exception {
        when(kitchenService.compareChefCounts()).thenReturn(List.of(
            "Chế độ 1 đầu bếp hoàn thành trong 12.0 giây",
            "Chế độ 3 đầu bếp hoàn thành trong 5.0 giây",
            "Chế độ 5 đầu bếp hoàn thành trong 3.0 giây"
        ));

        mockMvc.perform(post("/api/compare"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.benchmarkHistory").isArray())
            .andExpect(jsonPath("$.benchmarkHistory.length()").value(3))
            .andExpect(jsonPath("$.benchmarkHistory[0]").value("Chế độ 1 đầu bếp hoàn thành trong 12.0 giây"));
    }

    @Test
    void returnsConflictWhenComparisonCannotRun() throws Exception {
        doThrow(new IllegalStateException("Không thể so sánh khi phiên nấu đang chạy."))
            .when(kitchenService).compareChefCounts();

        mockMvc.perform(post("/api/compare"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("Không thể so sánh khi phiên nấu đang chạy."));
    }

    @Test
    void returnsConflictWhenStartingWhileComparing() throws Exception {
        doThrow(new IllegalStateException("Đang so sánh hiệu năng, vui lòng chờ hoàn tất."))
            .when(kitchenService).startSimulation(3);

        mockMvc.perform(post("/api/start"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("Đang so sánh hiệu năng, vui lòng chờ hoàn tất."));
    }
}
