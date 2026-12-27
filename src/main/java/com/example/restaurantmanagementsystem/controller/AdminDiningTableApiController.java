package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class AdminDiningTableApiController {

    private final DiningTableService diningTableService;
    private final CustomerOrderService customerOrderService;

    public AdminDiningTableApiController(DiningTableService diningTableService, CustomerOrderService customerOrderService) {
        this.diningTableService = diningTableService;
        this.customerOrderService = customerOrderService;
    }

    @GetMapping
    public Map<String, Object> overview() {
        return Map.of(
                "tables", diningTableService.getAdminTables(),
                "unlockRequests", diningTableService.getUnlockRequests()
        );
    }

    @GetMapping("/{tableId}/view-orders")
    public ResponseEntity<?> viewTableOrders(@PathVariable int tableId) {
        try {
            String sessionId = diningTableService.getActiveSessionId(tableId);
            if (sessionId == null) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "Bàn không còn được sử dụng."));
            }
            return ResponseEntity.ok(customerOrderService.getTableOrderSummaries(tableId, sessionId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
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
                customerOrderService.approveTableUnlock(tableId, sessionId,
                        () -> diningTableService.approveUnlock(tableId, requestId));
            }
            return ResponseEntity.ok(Map.of("message", "Đã duyệt trả bàn " + tableId + "."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{tableId}/release")
    public ResponseEntity<?> releaseTable(@PathVariable int tableId) {
        try {
            String sessionId = diningTableService.getActiveSessionId(tableId);
            if (sessionId == null) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "Bàn không còn được sử dụng."));
            }
            customerOrderService.approveTableUnlock(tableId, sessionId, () -> {
                if (!diningTableService.releaseAdminSession(tableId, sessionId)) {
                    throw new IllegalStateException("Phiên sử dụng bàn đã thay đổi. Vui lòng tải lại.");
                }
            });
            return ResponseEntity.ok(Map.of("message", "Đã trả bàn " + tableId + "."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }
}
