package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tables")
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class DiningTableApiController {

    private final DiningTableService diningTableService;
    private final CustomerOrderService customerOrderService;

    public DiningTableApiController(DiningTableService diningTableService, CustomerOrderService customerOrderService) {
        this.diningTableService = diningTableService;
        this.customerOrderService = customerOrderService;
    }

    @GetMapping
    public List<Map<String, Object>> listTables() {
        return withoutSessionIds(diningTableService.getTables());
    }

    @PostMapping("/{tableId}/use")
    public ResponseEntity<?> startUse(
            @PathVariable int tableId,
            @RequestBody(required = false) TableUseRequest request
    ) {
        try {
            return ResponseEntity.ok(diningTableService.startUse(
                    tableId,
                    request == null ? null : request.customerPhone()
            ));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{tableId}/access")
    public ResponseEntity<?> verifyTableAccess(
            @PathVariable int tableId,
            @RequestBody TableAccessRequest request
    ) {
        if (request == null || request.accessCode() == null
                || !request.accessCode().matches("\\d{3}")) {
            return ResponseEntity.badRequest().body(Map.of("message", "Nhập mã bàn gồm đúng 3 chữ số."));
        }
        try {
            String activeSessionId = diningTableService.getActiveSessionId(tableId);
            if (activeSessionId == null
                    || request.sessionId() != null && !activeSessionId.equals(request.sessionId())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "code", "TABLE_SESSION_EXPIRED",
                        "message", "Phiên sử dụng bàn đã kết thúc. Vui lòng chọn bàn khác."
                ));
            }
            String sessionId = diningTableService.verifyAccessCodeForEntry(
                    tableId, request.sessionId(), request.accessCode());
            if (sessionId == null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("message", "Mã bàn không đúng hoặc đã tạm khóa. Hãy thử lại sau."));
            }
            return ResponseEntity.ok(Map.of("verified", true, "sessionId", sessionId));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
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
                    request.appointmentAtMillis(),
                    request.customerName(),
                    request.customerPhone()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{tableId}/unlock-requests")
    public ResponseEntity<?> requestUnlock(
            @PathVariable int tableId,
            @RequestParam String sessionId,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        try {
            if (!diningTableService.verifyAccessCode(tableId, sessionId, accessCode)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
            }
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
            @RequestParam String sessionId,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        try {
            if (!diningTableService.verifyAccessCode(tableId, sessionId, accessCode)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
            }
            return ResponseEntity.ok(customerOrderService.getTableOrderSummaries(tableId, sessionId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private List<Map<String, Object>> withoutSessionIds(List<Map<String, Object>> tables) {
        for (Map<String, Object> table : tables) {
            table.remove("sessionId");
        }
        return tables;
    }

    public record TableUseRequest(String customerPhone) {
    }

    public record TableAccessRequest(String sessionId, String accessCode) {
    }

    public record ReserveTableRequest(Long appointmentAtMillis, String customerName, String customerPhone) {
    }
}
