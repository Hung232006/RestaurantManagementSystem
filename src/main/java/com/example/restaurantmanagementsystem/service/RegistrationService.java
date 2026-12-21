package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.AppUserEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;

    @Autowired
    public RegistrationService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.security.admin-username:admin}") String adminUsername
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername == null ? "admin" : adminUsername.trim().toLowerCase();
    }

    public RegistrationService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder) {
        this(appUserRepository, passwordEncoder, "admin");
    }

    @Transactional
    public void register(String username, String password, String confirmPassword) {
        String normalizedUsername = username == null ? "" : username.trim().toLowerCase();

        if (!normalizedUsername.matches("[a-z0-9._-]{3,50}")) {
            throw new IllegalArgumentException(
                "Username cần từ 3 đến 50 ký tự; chỉ dùng chữ, số, dấu chấm, gạch dưới hoặc gạch ngang."
            );
        }
        if (normalizedUsername.equals(adminUsername)) {
            throw new IllegalArgumentException("Username này được dành riêng cho quản trị viên.");
        }
        if (password == null || password.length() < 6 || password.length() > 72) {
            throw new IllegalArgumentException("Mật khẩu cần từ 6 đến 72 ký tự.");
        }
        if (!password.equals(confirmPassword)) {
            throw new IllegalArgumentException("Mật khẩu xác nhận không khớp.");
        }
        if (appUserRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new IllegalArgumentException("Username này đã được sử dụng.");
        }

        appUserRepository.save(new AppUserEntity(
            normalizedUsername,
            passwordEncoder.encode(password)
        ));
    }
}
