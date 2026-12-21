package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/tables")
public class AdminDiningTableApiController {

    private final DiningTableService diningTableService;
    private final KitchenService kitchenService;

    public AdminDiningTableApiController(DiningTableService diningTableService, KitchenService kitchenService) {
        this.diningTableService = diningTableService;
        this.kitchenService = kitchenService;
    }

    @GetMapping
    public Map<String, Object> overview() {
        return Map.of(
                "tables", withInvoices(diningTableService.getTables()),
                "unlockRequests", diningTableService.getUnlockRequests()
        );
    }

    @PostMapping("/{tableId}/unlock-requests/{requestId}/approve")
    public ResponseEntity<?> approveUnlock(
            @PathVariable int tableId,
            @PathVariable long requestId
    ) {
        try {
            String sessionId = diningTableService.getActiveSessionId(tableId);
            if (sessionId == null) {
                diningTableService.approveUnlock(tableId, requestId);
            } else {
                kitchenService.approveTableUnlock(tableId, sessionId,
                        () -> diningTableService.approveUnlock(tableId, requestId));
            }
            return ResponseEntity.ok(Map.of("message", "Đã duyệt mở khóa bàn " + tableId + "."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    private java.util.List<Map<String, Object>> withInvoices(java.util.List<Map<String, Object>> tables) {
        for (Map<String, Object> table : tables) {
            Integer tableId = (Integer) table.get("id");
            String sessionId = diningTableService.getActiveSessionId(tableId);
            java.util.List<Map<String, Object>> orders = sessionId == null
                    ? java.util.List.of() : kitchenService.getTableOrderSummaries(tableId, sessionId);
            long totalVnd = orders.stream()
                    .filter(order -> "UNPAID".equals(order.get("paymentStatus")))
                    .mapToLong(order -> ((Number) order.get("price")).longValue()
                            * ((Number) order.get("qty")).longValue())
                    .sum();
            table.put("invoiceOrderCount", orders.stream()
                    .filter(order -> "UNPAID".equals(order.get("paymentStatus"))).count());
            table.put("invoiceTotalVnd", totalVnd);
            table.remove("sessionId");
        }
        return tables;
    }
}
