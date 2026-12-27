package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.CustomerOrderService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/customer/orders")
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class CustomerOrderApiController {

    private final CustomerOrderService customerOrderService;
    private final DiningTableService diningTableService;

    public CustomerOrderApiController(CustomerOrderService customerOrderService, DiningTableService diningTableService) {
        this.customerOrderService = customerOrderService;
        this.diningTableService = diningTableService;
    }

    @PostMapping("/start-cooking")
    public ResponseEntity<?> startCooking(
            @RequestBody(required = false) StartCookingRequest request,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        if (request == null || request.tableId() == null || request.tableSessionId() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Thiếu thông tin bàn cần bắt đầu nấu."));
        }
        if (!diningTableService.verifyAccessCode(request.tableId(), request.tableSessionId(), accessCode)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).body(Map.of(
                    "code", "TABLE_SESSION_EXPIRED",
                    "message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc. Vui lòng quay lại trang chọn bàn."
            ));
        }
        try {
            boolean started = customerOrderService.startTableInvoice(request.tableId(), request.tableSessionId());
            return started
                    ? ResponseEntity.ok(Map.of("started", true))
                    : ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                            .body(Map.of("message", "Hóa đơn này không còn món chờ nấu. Vui lòng tải lại trạng thái hóa đơn."));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    // Nhận danh sách món khi khách gửi đơn hoặc bấm "+ Thêm 12 món giả lập"
    @PostMapping
    public ResponseEntity<?> addOrders(
            @RequestBody List<CustomerOrderItemRequest> items,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        try {
            if (items == null || items.isEmpty() || items.stream().anyMatch(item -> item == null
                    || item.tableId() == null || item.tableSessionId() == null || item.tableSessionId().isBlank())) {
                throw new IllegalArgumentException("Mỗi đơn hàng phải gắn với một bàn đang sử dụng.");
            }
            CustomerOrderItemRequest firstItem = items.get(0);
            if (!diningTableService.verifyAccessCode(firstItem.tableId(), firstItem.tableSessionId(), accessCode)) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).body(Map.of(
                        "code", "TABLE_SESSION_EXPIRED",
                        "message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc. Vui lòng quay lại trang chọn bàn."
                ));
            }
            return ResponseEntity.ok(customerOrderService.addCustomerOrder(items));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    // Xử lý hủy món (DELETE /api/customer/orders/{orderId})
    @DeleteMapping("/{orderId}")
    public ResponseEntity<?> cancelOrder(
            @PathVariable String orderId,
            @RequestParam Integer tableId,
            @RequestParam String sessionId,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        if (!diningTableService.verifyAccessCode(tableId, sessionId, accessCode)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
        }
        boolean canceled = customerOrderService.cancelCustomerOrder(orderId, tableId, sessionId);
        if (!canceled) {
            return ResponseEntity.badRequest().body(Map.of("message", "Không thể hủy món sau khi bếp đã bắt đầu nấu."));
        }
        return ResponseEntity.ok(Map.of("message", "Đã hủy món " + orderId));
    }

    // Xem trạng thái chi tiết của một đơn khách
    @GetMapping("/{orderId}")
    public ResponseEntity<?> getOrderStatus(
            @PathVariable String orderId,
            @RequestParam Integer tableId,
            @RequestParam String sessionId,
            @RequestHeader(name = "X-Table-Access-Code", required = false) String accessCode
    ) {
        try {
            if (!diningTableService.verifyAccessCode(tableId, sessionId, accessCode)) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                        .body(Map.of("message", "Mã bàn không hợp lệ hoặc phiên bàn đã kết thúc."));
            }
            Map<String, Object> status = customerOrderService.getCustomerOrderStatus(orderId);
            if (Boolean.TRUE.equals(status.get("found"))
                    && (!tableId.equals(status.get("tableId")) || !sessionId.equals(status.get("tableSessionId")))) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(status);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    public record StartCookingRequest(Integer tableId, String tableSessionId) {
    }
}
