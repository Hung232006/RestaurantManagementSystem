package com.example.restaurantmanagementsystem.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.web.csrf.CsrfToken;

@Controller
public class KitchenController {

    @GetMapping("/index.html")
    public String overview() {
        return "index";
    }

    @GetMapping({"/", "/user", "/user.html"})
    public String publicUserOrdering(Model model, HttpServletRequest request) {
        materializeCsrfToken(request);
        model.addAttribute("showAdmin", false);
        return "user";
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

    private void materializeCsrfToken(HttpServletRequest request) {
        Object csrfAttribute = request.getAttribute("_csrf");
        if (csrfAttribute instanceof CsrfToken csrfToken) {
            csrfToken.getToken();
        }
    }
}
