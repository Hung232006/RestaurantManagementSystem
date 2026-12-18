package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.model.SimulationStatus;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalTime;
import java.util.List;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KitchenApiControllerTest {

    private KitchenService kitchenService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        kitchenService = mock(KitchenService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new KitchenApiController(kitchenService))
                .build();
    }

    @Test
    void statusReturnsJsonContractExpectedByFrontend() throws Exception {
        CookingLog logEntry = new CookingLog(
                "Đầu bếp 1",
                "1",
                "Phở bò",
                LocalTime.of(10, 0, 0),
                LocalTime.of(10, 0, 4),
                4
        );
        SimulationStatus snapshot = new SimulationStatus(
                true,
                false,
                "RUNNING",
                3,
                1.5,
                List.of(
                        new SimulationStatus.DishView("1", "Phở bò", "COOKING", 4, "Đầu bếp 1"),
                        new SimulationStatus.DishView("2", "Bún chả", "WAITING", 2, null)
                ),
                List.of(
                        new SimulationStatus.ChefStatView("Đầu bếp 1", "Phở bò (4s)", 0, 0)
                ),
                List.of(logEntry),
                List.of()
        );
        when(kitchenService.getStatus()).thenReturn(snapshot);

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRunning").value(true))
                .andExpect(jsonPath("$.isFinished").value(false))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.chefCount").value(3))
                .andExpect(jsonPath("$.elapsedSeconds").value(1.5))
                .andExpect(jsonPath("$.dishes[0].id").value("1"))
                .andExpect(jsonPath("$.dishes[0].name").value("Phở bò"))
                .andExpect(jsonPath("$.dishes[0].status").value("COOKING"))
                .andExpect(jsonPath("$.dishes[0].cookTimeSeconds").value(4))
                .andExpect(jsonPath("$.dishes[0].chefName").value("Đầu bếp 1"))
                .andExpect(jsonPath("$.chefStats[0].chefName").value("Đầu bếp 1"))
                .andExpect(jsonPath("$.chefStats[0].currentDish").value("Phở bò (4s)"))
                .andExpect(jsonPath("$.chefStats[0].dishesCooked").value(0))
                .andExpect(jsonPath("$.chefStats[0].totalCookTimeSeconds").value(0))
                .andExpect(jsonPath("$.logs[0].chefName").value("Đầu bếp 1"))
                .andExpect(jsonPath("$.logs[0].dishName").value("Phở bò"))
                .andExpect(jsonPath("$.logs[0].startTime").value("10:00:00"))
                .andExpect(jsonPath("$.logs[0].endTime").value("10:00:04"))
                .andExpect(jsonPath("$.logs[0].durationSeconds").value(4))
                .andExpect(jsonPath("$.benchmarkHistory").isArray());
    }

    @Test
    void generateMenuUsesDefaultCountAndReturnsOk() throws Exception {
        doNothing().when(kitchenService).generateMenu(15);

        mockMvc.perform(post("/api/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(15));

        verify(kitchenService).generateMenu(15);
    }

    @Test
    void generateMenuRejectsInvalidCountWithBadRequest() throws Exception {
        doThrow(new IllegalArgumentException("Số lượng món ăn phải từ 10 đến 20."))
                .when(kitchenService).generateMenu(9);

        mockMvc.perform(post("/api/menu").param("count", "9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Số lượng món ăn phải từ 10 đến 20."));
    }

    @Test
    void startSimulationUsesDefaultThreeChefs() throws Exception {
        doNothing().when(kitchenService).startSimulation(3);

        mockMvc.perform(post("/api/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chefs").value(3));

        verify(kitchenService).startSimulation(3);
    }

    @Test
    void startSimulationPassesRequestedChefCount() throws Exception {
        doNothing().when(kitchenService).startSimulation(5);

        mockMvc.perform(post("/api/start").param("chefs", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chefs").value(5));

        verify(kitchenService).startSimulation(5);
    }

    @Test
    void startSimulationReturnsBadRequestForInvalidChefCount() throws Exception {
        doThrow(new IllegalArgumentException("Số lượng đầu bếp N phải lớn hơn hoặc bằng 1."))
                .when(kitchenService).startSimulation(0);

        mockMvc.perform(post("/api/start").param("chefs", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Số lượng đầu bếp N phải lớn hơn hoặc bằng 1."));
    }

    @Test
    void startSimulationReturnsConflictWhenAlreadyRunning() throws Exception {
        doThrow(new IllegalStateException("Phiên mô phỏng đang chạy, không thể bắt đầu phiên mới."))
                .when(kitchenService).startSimulation(3);

        mockMvc.perform(post("/api/start").param("chefs", "3"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Phiên mô phỏng đang chạy, không thể bắt đầu phiên mới."));
    }
}
