package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.model.SimulationStatus;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class KitchenApiController {

    private final KitchenService kitchenService;

    public KitchenApiController(KitchenService kitchenService) {
        this.kitchenService = kitchenService;
    }

    @PostMapping("/menu")
    public ResponseEntity<Map<String, Object>> generateMenu(
            @RequestParam(defaultValue = "15") int count
    ) {
        try {
            kitchenService.generateMenu(count);
            return ResponseEntity.ok(Map.of(
                    "message", "Đã tạo danh sách món ăn.",
                    "count", count
            ));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
        }
    }

    @PostMapping("/start")
    public ResponseEntity<Map<String, Object>> startSimulation(
            @RequestParam(defaultValue = "3") int chefs
    ) {
        try {
            kitchenService.startSimulation(chefs);
            return ResponseEntity.ok(Map.of(
                    "message", "Đã bắt đầu phiên mô phỏng.",
                    "chefs", chefs
            ));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
        }
    }

    @GetMapping("/status")
    public SimulationStatus status() {
        return kitchenService.getStatus();
    }
}
