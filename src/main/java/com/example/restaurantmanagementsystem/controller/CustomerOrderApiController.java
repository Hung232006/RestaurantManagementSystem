package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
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

    // Nhận danh sách món khi khách gửi đơn hoặc bấm "+ Thêm 12 món giả lập"
    @PostMapping
    public ResponseEntity<?> addOrders(@RequestBody List<CustomerOrderItemRequest> items) {
        try {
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
    public ResponseEntity<?> cancelOrder(@PathVariable String orderId) {
        boolean canceled = kitchenService.cancelCustomerOrder(orderId);
        if (!canceled) {
            return ResponseEntity.badRequest().body(Map.of("message", "Không thể hủy món sau khi bếp đã bắt đầu nấu."));
        }
        return ResponseEntity.ok(Map.of("message", "Đã hủy món " + orderId));
    }

    // Xem trạng thái chi tiết của một đơn khách
    @GetMapping("/{orderId}")
    public ResponseEntity<?> getOrderStatus(@PathVariable String orderId) {
        return ResponseEntity.ok(kitchenService.getCustomerOrderStatus(orderId));
    }
}