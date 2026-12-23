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
                "tables", withoutSessionIds(diningTableService.getTables()),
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

    private java.util.List<Map<String, Object>> withoutSessionIds(java.util.List<Map<String, Object>> tables) {
        for (Map<String, Object> table : tables) {
            table.remove("sessionId");
        }
        return tables;
    }
}
