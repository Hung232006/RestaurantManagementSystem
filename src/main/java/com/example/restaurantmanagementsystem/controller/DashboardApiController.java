package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DashboardService;
import com.example.restaurantmanagementsystem.service.KitchenService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class DashboardApiController {

    private final DashboardService dashboardService;
    private final KitchenService kitchenService;

    public DashboardApiController(DashboardService dashboardService, KitchenService kitchenService) {
        this.dashboardService = dashboardService;
        this.kitchenService = kitchenService;
    }

    @GetMapping("/api/me")
    public Map<String, Object> currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Map.of("authenticated", false, "username", "", "role", "GUEST", "isAdmin", false);
        }
        boolean isAdmin = hasAdminRole(authentication);
        return Map.of(
                "authenticated", true,
                "username", authentication.getName(),
                "role", isAdmin ? "ADMIN" : "USER",
                "roleLabel", isAdmin ? "Quản trị viên" : "Nhân viên",
                "isAdmin", isAdmin
        );
    }

    @GetMapping("/api/dashboard/summary")
    public Map<String, Object> summary(Authentication authentication) {
        return dashboardService.getSummary(hasAdminRole(authentication));
    }

    @GetMapping("/api/admin/payments")
    public Map<String, Object> adminPayments(
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false, defaultValue = "") String q
    ) {
        return dashboardService.getAdminPayments(status, q);
    }

    @GetMapping("/api/admin/orders")
    public List<Map<String, Object>> adminOrders(
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false, defaultValue = "") String q
    ) {
        return dashboardService.getAdminOrderHistory(status, q);
    }

    @GetMapping("/api/customer/menu")
    public List<Map<String, Object>> menuCatalog() {
        return kitchenService.getMenuCatalog();
    }

    private boolean hasAdminRole(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
