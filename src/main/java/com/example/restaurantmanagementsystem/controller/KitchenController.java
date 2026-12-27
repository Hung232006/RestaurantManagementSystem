package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.DiningTableService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Controller
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class KitchenController {

    private final DiningTableService diningTableService;

    public KitchenController(DiningTableService diningTableService) {
        this.diningTableService = diningTableService;
    }

    @GetMapping("/index.html")
    public String overview() {
        return "index";
    }

    @GetMapping({"/", "/home"})
    public String customerHome(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "home";
    }

    @GetMapping("/menu")
    public String customerMenu(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "menu";
    }

    @GetMapping("/cart")
    public String customerCart(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "cart";
    }

    @GetMapping("/checkout")
    public String customerCheckout(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "checkout";
    }

    @GetMapping("/payments/history")
    public String customerPaymentHistory(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "payment-history";
    }

    @GetMapping("/account")
    public String customerAccount(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        return "account";
    }

    @GetMapping({"/tables", "/reservations"})
    public String tableLanding(Model model, HttpServletRequest request, Authentication authentication) {
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", false);
        model.addAttribute("showPublicApprovals", false);
        return "tables";
    }

    @GetMapping({"/user", "/user.html"})
    public String publicUserOrdering(
            Model model,
            HttpServletRequest request,
            @RequestParam(required = false) Integer tableId,
            @RequestParam(required = false) String sessionId
    ) {
        if (tableId == null || !diningTableService.isActiveSession(tableId, sessionId)) return "redirect:/";
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", false);
        model.addAttribute("tableId", tableId);
        model.addAttribute("tableSessionId", sessionId);
        return "user";
    }

    @GetMapping("/admin/tables/{tableId}/view")
    public String adminTableView(
            Model model,
            HttpServletRequest request,
            @org.springframework.web.bind.annotation.PathVariable Integer tableId
    ) {
        String sessionId = diningTableService.getActiveSessionId(tableId);
        if (sessionId == null) return "redirect:/admin/tables";
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", false);
        model.addAttribute("tableViewOnly", true);
        model.addAttribute("isAdmin", true);
        model.addAttribute("tableId", tableId);
        model.addAttribute("tableSessionId", sessionId);
        return "user";
    }

    @GetMapping({"/thanhtoanthanhcong.html", "/payment-result"})
    public String paymentSuccess() {
        return "thanhtoanthanhcong";
    }

    @GetMapping("/dishes.html")
    public String dishes() {
        return "dishes";
    }

    @GetMapping("/chefs.html")
    public String chefs() {
        return "chefs";
    }

    @GetMapping("/queue.html")
    public String queue() {
        return "queue";
    }

    @GetMapping("/logs.html")
    public String logs() {
        return "logs";
    }

    @GetMapping("/analytics.html")
    public String analytics() {
        return "analytics";
    }

    @GetMapping("/admin/orders")
    public String adminOrdering(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", true);
        return "user";
    }

    @GetMapping("/admin/tables")
    public String adminTables(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", true);
        return "tables";
    }

    @GetMapping("/admin/payments")
    public String adminPayments(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", true);
        return "payments";
    }

    private void materializeCsrfToken(HttpServletRequest request) {
        Object csrfAttribute = request.getAttribute("_csrf");
        if (csrfAttribute instanceof CsrfToken csrfToken) {
            csrfToken.getToken();
        }
    }
}
