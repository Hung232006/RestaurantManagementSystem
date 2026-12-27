package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.entity.AppUserEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/account")
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
public class AccountApiController {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountApiController(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/profile")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getProfile(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Vui lòng đăng nhập để xem thông tin tài khoản."));
        }
        String username = authentication.getName();
        AppUserEntity user = appUserRepository.findByUsernameIgnoreCase(username).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "Không tìm thấy thông tin tài khoản."));
        }
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("username", user.getUsername());
        profile.put("role", isAdmin ? "ADMIN" : "USER");
        profile.put("roleLabel", isAdmin ? "Quản trị viên" : "Khách hàng / Nhân viên");
        profile.put("enabled", user.isEnabled());
        profile.put("createdAt", user.getCreatedAt());
        profile.put("isAdmin", isAdmin);
        return ResponseEntity.ok(profile);
    }

    @PostMapping("/change-password")
    @Transactional
    public ResponseEntity<?> changePassword(
            @RequestBody(required = false) ChangePasswordRequest request,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Vui lòng đăng nhập để đổi mật khẩu."));
        }
        if (request == null || request.currentPassword() == null || request.currentPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng nhập mật khẩu hiện tại."));
        }
        String newPassword = request.newPassword();
        String confirmPassword = request.confirmPassword();
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 72) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mật khẩu mới phải từ 6 đến 72 ký tự."));
        }
        if (!newPassword.equals(confirmPassword)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mật khẩu xác nhận không khớp."));
        }
        if (newPassword.equals(request.currentPassword())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mật khẩu mới phải khác mật khẩu hiện tại."));
        }

        AppUserEntity user = appUserRepository.findByUsernameIgnoreCase(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "Không tìm thấy tài khoản."));
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Mật khẩu hiện tại không chính xác."));
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        return ResponseEntity.ok(Map.of("message", "Đổi mật khẩu thành công."));
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword, String confirmPassword) {
    }
}
