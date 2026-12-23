package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class AuthController {

    private final RegistrationService registrationService;

    public AuthController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/login")
    public String login(HttpServletRequest request) {
        // CSRF tokens are deferred by Spring Security. Materialize it before
        // Thymeleaf writes the large login page and commits the HTTP response.
        Object csrfAttribute = request.getAttribute("_csrf");
        if (csrfAttribute instanceof CsrfToken csrfToken) {
            csrfToken.getToken();
        }
        return "login";
    }

    @PostMapping("/register")
    public String register(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam("confirmPassword") String confirmPassword,
            RedirectAttributes redirectAttributes
    ) {
        try {
            registrationService.register(username, password, confirmPassword);
            return "redirect:/login?registered=true";
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addAttribute("registerError", exception.getMessage());
            return "redirect:/login";
        } catch (DataIntegrityViolationException exception) {
            redirectAttributes.addAttribute("registerError", "Username này đã được sử dụng.");
            return "redirect:/login";
        }
    }
}
