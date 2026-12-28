package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.AppUserEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;
    private final String adminUsername;

    @Autowired
    public DatabaseUserDetailsService(
            AppUserRepository appUserRepository,
            @Value("${app.security.admin-username:admin}") String adminUsername
    ) {
        this.appUserRepository = appUserRepository;
        this.adminUsername = adminUsername == null ? "admin" : adminUsername.trim();
    }

    public DatabaseUserDetailsService(AppUserRepository appUserRepository) {
        this(appUserRepository, "admin");
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        AppUserEntity account = appUserRepository.findByUsernameIgnoreCase(username)
            .orElseThrow(() -> new UsernameNotFoundException("Account not found"));

        String role = normalizeRole(account.getRole());
        if (account.getUsername().equalsIgnoreCase(adminUsername)) role = "ADMIN";
        return User.withUsername(account.getUsername())
            .password(account.getPasswordHash())
            .roles(role)
            .disabled(!account.isEnabled())
            .build();
    }

    private String normalizeRole(String role) {
        String normalized = role == null ? "USER" : role.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ROLE_")) normalized = normalized.substring("ROLE_".length());
        return normalized.isBlank() ? "USER" : normalized;
    }
}
