package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.payment.service.VnPayPaymentService;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class KitchenApiController {

    private final KitchenService kitchenService;
    private final CustomerOrderService customerOrderService;
    private final VnPayPaymentService paymentService;

    @Autowired
    public KitchenApiController(KitchenService kitchenService, CustomerOrderService customerOrderService,
            VnPayPaymentService paymentService) {
        this.kitchenService = kitchenService;
        this.customerOrderService = customerOrderService;
        this.paymentService = paymentService;
    }

    public KitchenApiController(KitchenService kitchenService, VnPayPaymentService paymentService) {
        this(kitchenService, null, paymentService);
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>(kitchenService.getStatus());
        List<Map<String, Object>> customerKitchenItems = customerOrderService == null
                ? List.of() : customerOrderService.getKitchenItems();
        List<Map<String, Object>> dishes = new ArrayList<>();
        Object simulationDishes = status.get("dishes");
        if (simulationDishes instanceof List<?> list) {
            for (Object item : list) if (item instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked") Map<String, Object> dish = (Map<String, Object>) map;
                dishes.add(dish);
            }
        }
        dishes.addAll(customerKitchenItems);
        status.put("dishes", dishes);
        Map<String, Map<String, Object>> mergedChefs = new LinkedHashMap<>();
        Object simulationChefStats = status.get("chefStats");
        if (simulationChefStats instanceof List<?> list) {
            for (Object item : list) if (item instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked") Map<String, Object> chef = (Map<String, Object>) map;
                String name = String.valueOf(chef.getOrDefault("chefName", "")).trim();
                if (!name.isEmpty()) mergedChefs.put(name, new LinkedHashMap<>(chef));
            }
        }
        if (customerOrderService != null) {
            for (Map<String, Object> realChef : customerOrderService.getKitchenChefStats()) {
                String name = String.valueOf(realChef.getOrDefault("chefName", "")).trim();
                if (name.isEmpty()) continue;
                Map<String, Object> existing = mergedChefs.get(name);
                if (existing == null) {
                    mergedChefs.put(name, new LinkedHashMap<>(realChef));
                } else {
                    int cooked = toInt(existing.get("dishesCooked")) + toInt(realChef.get("dishesCooked"));
                    int totalSec = toInt(existing.get("totalCookTimeSeconds")) + toInt(realChef.get("totalCookTimeSeconds"));
                    existing.put("dishesCooked", cooked);
                    existing.put("totalCookTimeSeconds", totalSec);
                    String current = String.valueOf(realChef.getOrDefault("currentDish", "—"));
                    if (!current.isBlank() && !"—".equals(current)) {
                        existing.put("currentDish", current);
                    }
                }
            }
        }
        status.put("chefStats", new ArrayList<>(mergedChefs.values()));
        List<Map<String, Object>> logs = new ArrayList<>();
        if (customerOrderService != null) logs.addAll(customerOrderService.getKitchenLogs());
        Object simulationLogs = status.get("logs");
        if (simulationLogs instanceof List<?> list) {
            List<Map<String, Object>> simLogList = new ArrayList<>();
            for (Object item : list) if (item instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked") Map<String, Object> log = (Map<String, Object>) map;
                simLogList.add(log);
            }
            Collections.reverse(simLogList);
            logs.addAll(simLogList);
        }
        status.put("logs", logs);
        boolean hasCookingCustomerOrder = customerKitchenItems.stream()
                .anyMatch(item -> "COOKING".equals(item.get("status")));
        boolean hasPendingCustomerOrders = customerKitchenItems.stream()
                .anyMatch(item -> "WAITING".equals(item.get("status"))
                        || "QUEUED".equals(item.get("status")));
        boolean isRunning = Boolean.TRUE.equals(status.get("isRunning")) || hasCookingCustomerOrder;
        status.put("isRunning", isRunning);
        status.put("hasPendingOrders", hasPendingCustomerOrders);
        status.put("isBusy", isRunning || hasPendingCustomerOrders);
        return status;
    }

    @GetMapping("/api/customer/status")
    public Map<String, Object> customerStatus() {
        int chefCount = ((Number) kitchenService.getStatus().getOrDefault("chefCount", 3)).intValue();
        return customerOrderService == null ? kitchenService.getPublicKitchenSummary()
                : customerOrderService.getPublicKitchenSummary(chefCount);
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
            boolean started = customerOrderService.startTableInvoice(request.tableId(), request.tableSessionId());
            return started
                    ? ResponseEntity.ok(kitchenService.getStatus())
                    : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                            "message", "Hóa đơn này không còn món chờ nấu. Vui lòng tải lại trạng thái hóa đơn."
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
            List<String> results = kitchenService.compareChefCounts();
            boolean allZero = results != null && !results.isEmpty()
                    && results.stream().allMatch(s -> s != null && s.contains("0.0 giây"));
            if (allZero && customerOrderService != null) {
                List<String> realEstimate = customerOrderService.estimateChefComparison();
                if (realEstimate != null && !realEstimate.isEmpty()) {
                    results = realEstimate;
                }
            }
            return ResponseEntity.ok(Map.of("benchmarkHistory", results == null ? List.of() : results));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    private int toInt(Object value) {
        if (value instanceof Number n) return n.intValue();
        try {
            return value == null ? 0 : Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
