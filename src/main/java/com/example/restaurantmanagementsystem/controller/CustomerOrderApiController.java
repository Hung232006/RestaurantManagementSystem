package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.service.DiningTableService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/customer/orders")
public class CustomerOrderApiController {

    @Autowired
    private KitchenService kitchenService;
    @Autowired
    private DiningTableService diningTableService;

    // Nhận danh sách món khi khách gửi đơn hoặc bấm "+ Thêm 12 món giả lập"
    @PostMapping
    public ResponseEntity<?> addOrders(@RequestBody List<CustomerOrderItemRequest> items) {
        try {
            if (items == null || items.isEmpty() || items.stream().anyMatch(item -> item == null
                    || item.tableId() == null || item.tableSessionId() == null || item.tableSessionId().isBlank())) {
                throw new IllegalArgumentException("Mỗi đơn hàng phải gắn với một bàn đang sử dụng.");
            }
            CustomerOrderItemRequest firstItem = items.get(0);
            if (!diningTableService.isActiveSession(firstItem.tableId(), firstItem.tableSessionId())) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).body(Map.of(
                        "code", "TABLE_SESSION_EXPIRED",
                        "message", "Phiên bàn đã hết hạn hoặc bàn đã được mở lại. Vui lòng quay lại trang chọn bàn."
                ));
            }
            return ResponseEntity.ok(kitchenService.addCustomerOrder(items));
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
            @RequestParam String sessionId
    ) {
        boolean canceled = kitchenService.cancelCustomerOrder(orderId, tableId, sessionId);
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
            @RequestParam String sessionId
    ) {
        try {
            if (!diningTableService.isActiveSession(tableId, sessionId)) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                        .body(Map.of("message", "Bàn không còn thuộc phiên sử dụng hiện tại."));
            }
            Map<String, Object> status = kitchenService.getCustomerOrderStatus(orderId);
            if (Boolean.TRUE.equals(status.get("found"))
                    && (!tableId.equals(status.get("tableId")) || !sessionId.equals(status.get("tableSessionId")))) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(status);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
