package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.AppUserEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import java.lang.reflect.Field;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DatabaseUserDetailsServiceTest {

    @Test
    void acceptsRoleAlreadyPrefixedWithRole() throws Exception {
        AppUserRepository repository = mock(AppUserRepository.class);
        AppUserEntity account = new AppUserEntity("kitchen-admin", "encoded-password");
        Field roleField = AppUserEntity.class.getDeclaredField("role");
        roleField.setAccessible(true);
        roleField.set(account, "ROLE_ADMIN");
        when(repository.findByUsernameIgnoreCase("kitchen-admin")).thenReturn(Optional.of(account));

        UserDetails details = new DatabaseUserDetailsService(repository, "admin")
                .loadUserByUsername("kitchen-admin");

        assertTrue(details.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())));
    }
}
