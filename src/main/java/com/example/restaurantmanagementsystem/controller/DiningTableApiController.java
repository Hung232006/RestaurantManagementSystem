package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tables")
public class DiningTableApiController {

    private final DiningTableService diningTableService;
    private final KitchenService kitchenService;

    public DiningTableApiController(DiningTableService diningTableService, KitchenService kitchenService) {
        this.diningTableService = diningTableService;
        this.kitchenService = kitchenService;
    }

    @GetMapping
    public List<Map<String, Object>> listTables() {
        return withInvoices(diningTableService.getTables());
    }

    @PostMapping("/{tableId}/use")
    public ResponseEntity<?> startUse(
            @PathVariable int tableId,
            @RequestBody(required = false) TableUseRequest request
    ) {
        try {
            return ResponseEntity.ok(diningTableService.startUse(
                    tableId,
                    request == null ? null : request.reservationToken()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{tableId}/reservations")
    public ResponseEntity<?> reserve(
            @PathVariable int tableId,
            @RequestBody ReserveTableRequest request
    ) {
        try {
            if (request == null || request.appointmentAtMillis() == null) {
                throw new IllegalArgumentException("Vui lòng nhập giờ hẹn đặt bàn.");
            }
            return ResponseEntity.ok(diningTableService.reserve(
                    tableId,
                    request.appointmentAtMillis()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{tableId}/unlock-requests")
    public ResponseEntity<?> requestUnlock(@PathVariable int tableId) {
        try {
            return ResponseEntity.ok(diningTableService.requestUnlock(tableId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{tableId}/orders")
    public ResponseEntity<?> tableOrders(
            @PathVariable int tableId,
            @RequestParam String sessionId
    ) {
        try {
            if (!diningTableService.isActiveSession(tableId, sessionId)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "Bàn này không còn thuộc phiên sử dụng hiện tại."));
            }
            return ResponseEntity.ok(kitchenService.getTableOrderSummaries(tableId, sessionId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private List<Map<String, Object>> withInvoices(List<Map<String, Object>> tables) {
        for (Map<String, Object> table : tables) {
            Integer tableId = (Integer) table.get("id");
            String sessionId = diningTableService.getActiveSessionId(tableId);
            List<Map<String, Object>> orders = sessionId == null
                    ? List.of() : kitchenService.getTableOrderSummaries(tableId, sessionId);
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

    public record TableUseRequest(String reservationToken) {
    }

    public record ReserveTableRequest(Long appointmentAtMillis) {
    }
}
