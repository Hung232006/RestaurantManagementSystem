package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class KitchenApiController {

    private final KitchenService kitchenService;

    public KitchenApiController(KitchenService kitchenService) {
        this.kitchenService = kitchenService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return kitchenService.getStatus();
    }

    @PostMapping("/menu")
    public ResponseEntity<?> generateMenu(@RequestParam(defaultValue = "15") int count) {
        try {
            return ResponseEntity.ok(kitchenService.generateMenu(count));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(message(exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(message(exception.getMessage()));
        }
    }

    @PostMapping("/customer/orders")
    public ResponseEntity<?> addCustomerOrder(@RequestBody java.util.List<CustomerOrderItemRequest> items) {
        try {
            kitchenService.addCustomerOrder(items);
            return ResponseEntity.accepted().body(Map.of("accepted", true));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(message(exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(message(exception.getMessage()));
        }
    }

    @GetMapping("/customer/orders/{orderId}")
    public ResponseEntity<Map<String, Object>> customerOrderStatus(
            @org.springframework.web.bind.annotation.PathVariable String orderId
    ) {
        Map<String, Object> status = kitchenService.getCustomerOrderStatus(orderId);
        return ResponseEntity.ok(status);
    }

    @GetMapping("/customer/status")
    public Map<String, Object> publicKitchenSummary() {
        return kitchenService.getPublicKitchenSummary();
    }

    @DeleteMapping("/customer/orders/{orderId}")
    public ResponseEntity<?> cancelCustomerOrder(@org.springframework.web.bind.annotation.PathVariable String orderId) {
        if (!kitchenService.cancelCustomerOrder(orderId)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(message("Chỉ có thể hủy món khi bếp chưa bắt đầu nấu."));
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/start")
    public ResponseEntity<?> start(@RequestParam(defaultValue = "3") int chefs) {
        try {
            if (!kitchenService.startSimulation(chefs)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(message("Phiên mô phỏng đang chạy."));
            }
            return ResponseEntity.accepted().body(kitchenService.getStatus());
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(message(exception.getMessage()));
        }
    }

    @PostMapping("/compare")
    public Map<String, Object> compare() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("benchmarkHistory", kitchenService.compareChefCounts());
        return response;
    }

    private Map<String, String> message(String message) {
        return Map.of("message", message);
    }
}
