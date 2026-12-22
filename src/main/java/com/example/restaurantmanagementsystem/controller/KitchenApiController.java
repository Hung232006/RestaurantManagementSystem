package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class KitchenApiController {

    private final KitchenService kitchenService;
    private final VnPayPaymentService paymentService;

    public KitchenApiController(KitchenService kitchenService, VnPayPaymentService paymentService) {
        this.kitchenService = kitchenService;
        this.paymentService = paymentService;
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        return kitchenService.getStatus();
    }

    @GetMapping("/api/customer/status")
    public Map<String, Object> customerStatus() {
        return kitchenService.getPublicKitchenSummary();
    }

    @DeleteMapping("/api/admin/kitchen")
    public ResponseEntity<?> resetKitchen() {
        try {
            if (paymentService.hasPendingTransactions()) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "Không thể xóa trắng khi giao dịch thanh toán đang chờ VNPay."));
            }
            int removedDishCount = kitchenService.resetKitchen();
            return ResponseEntity.ok(Map.of(
                    "message", "Đã xóa trắng dữ liệu bếp.",
                    "removedDishCount", removedDishCount
            ));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/api/admin/kitchen/simulation-orders")
    public ResponseEntity<?> addSimulationOrders(
            @RequestBody List<CustomerOrderItemRequest> items
    ) {
        try {
            return ResponseEntity.ok(kitchenService.addCustomerOrder(items));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/api/admin/kitchen/start-invoice")
    public ResponseEntity<?> startInvoice(@RequestBody StartInvoiceRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest().body(Map.of("message", "Thiếu thông tin hóa đơn cần nấu."));
            }
            boolean started = kitchenService.startTableInvoice(request.tableId(), request.tableSessionId(), 3);
            return started
                    ? ResponseEntity.ok(kitchenService.getStatus())
                    : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                            "message", "Bếp đang nấu hoặc hóa đơn này không còn món chờ nấu."
                    ));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/api/start")
    public ResponseEntity<?> start(@RequestParam(defaultValue = "3") int chefs) {
        try {
            boolean started = kitchenService.startSimulation(chefs);
            return started
                    ? ResponseEntity.ok(kitchenService.getStatus())
                    : ResponseEntity.status(409).body(Map.of("message", "Bếp đang chạy."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("message", e.getMessage()));
        }
    }

    public record StartInvoiceRequest(Integer tableId, String tableSessionId) {
    }

    @PostMapping("/api/menu")
    public ResponseEntity<?> generateMenu(@RequestParam(defaultValue = "15") int count) {
        try {
            return ResponseEntity.ok(kitchenService.generateMenu(count));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/api/compare")
    public ResponseEntity<?> compare() {
        try {
            return ResponseEntity.ok(Map.of("benchmarkHistory", kitchenService.compareChefCounts()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }
}
