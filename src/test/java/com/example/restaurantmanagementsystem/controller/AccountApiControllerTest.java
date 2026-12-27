package com.example.restaurantmanagementsystem.controller;

import com.example.restaurantmanagementsystem.entity.AppUserEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountApiControllerTest {

    private AppUserRepository appUserRepository;
    private PasswordEncoder passwordEncoder;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        appUserRepository = mock(AppUserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        mockMvc = MockMvcBuilders.standaloneSetup(
                new AccountApiController(appUserRepository, passwordEncoder)).build();
    }

    @Test
    void returnsUnauthorizedForUnauthenticatedProfile() throws Exception {
        mockMvc.perform(get("/api/account/profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsOnlyAuthenticatedUserProfile() throws Exception {
        AppUserEntity user = new AppUserEntity("khachhang1", passwordEncoder.encode("secret123"));
        when(appUserRepository.findByUsernameIgnoreCase("khachhang1")).thenReturn(Optional.of(user));

        var auth = new UsernamePasswordAuthenticationToken(
                "khachhang1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        mockMvc.perform(get("/api/account/profile").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("khachhang1"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.isAdmin").value(false));
    }

    @Test
    void changesPasswordWhenCurrentPasswordMatches() throws Exception {
        AppUserEntity user = new AppUserEntity("khachhang1", passwordEncoder.encode("oldPass1"));
        when(appUserRepository.findByUsernameIgnoreCase("khachhang1")).thenReturn(Optional.of(user));

        var auth = new UsernamePasswordAuthenticationToken(
                "khachhang1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        mockMvc.perform(post("/api/account/change-password")
                        .principal(auth)
                        .contentType("application/json")
                        .content("{\"currentPassword\":\"oldPass1\",\"newPassword\":\"newPass2\",\"confirmPassword\":\"newPass2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đổi mật khẩu thành công."));

        assertTrue(passwordEncoder.matches("newPass2", user.getPasswordHash()));
    }

    @Test
    void rejectsWrongCurrentPassword() throws Exception {
        AppUserEntity user = new AppUserEntity("khachhang1", passwordEncoder.encode("oldPass1"));
        when(appUserRepository.findByUsernameIgnoreCase("khachhang1")).thenReturn(Optional.of(user));

        var auth = new UsernamePasswordAuthenticationToken(
                "khachhang1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));

        mockMvc.perform(post("/api/account/change-password")
                        .principal(auth)
                        .contentType("application/json")
                        .content("{\"currentPassword\":\"wrongPass\",\"newPassword\":\"newPass2\",\"confirmPassword\":\"newPass2\"}"))
                .andExpect(status().isForbidden());
    }
}
