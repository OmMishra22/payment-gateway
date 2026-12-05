package com.securepay.user.service;

import com.securepay.user.model.AuthResponse;
import com.securepay.user.model.RegistrationRequest;
import com.securepay.user.model.User;
import com.securepay.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private UserRepository users;
    private org.springframework.security.crypto.password.PasswordEncoder encoder;
    private JwtService jwt;
    private BalanceService balances;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        jwt = mock(JwtService.class);
        balances = mock(BalanceService.class);
        authService = new AuthService(users, encoder, jwt, balances);
    }

    @Test
    void registrationAlwaysCreatesCustomerAndStoresEncodedPassword() {
        RegistrationRequest request = new RegistrationRequest();
        request.setName(" New User ");
        request.setEmail("NEW.USER@EXAMPLE.COM");
        request.setPhone("+91 9000000000");
        request.setPassword("a-strong-password");

        when(users.findByEmail("new.user@example.com")).thenReturn(Optional.empty());
        when(encoder.encode("a-strong-password")).thenReturn("bcrypt-hash");
        when(balances.saveUser(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(42L);
            return ResponseEntity.ok(saved);
        });
        when(jwt.generateToken(any(User.class))).thenReturn("test-jwt");
        when(jwt.getExpirationSeconds()).thenReturn(900L);

        AuthResponse response = authService.register(request);

        assertEquals("CUSTOMER", response.getRole());
        assertEquals(42L, response.getUserId());
        assertEquals("new.user@example.com", response.getEmail());
        verify(encoder).encode("a-strong-password");
        verify(balances).saveUser(argThat(user ->
                "CUSTOMER".equals(user.getRole())
                        && "bcrypt-hash".equals(user.getPasswordHash())
                        && "new.user@example.com".equals(user.getEmail())));
    }

    @Test
    void registrationRejectsDuplicateEmail() {
        RegistrationRequest request = new RegistrationRequest();
        request.setName("Existing User");
        request.setEmail("EXISTING@example.com");
        request.setPhone("+91 9000000000");
        request.setPassword("a-strong-password");
        when(users.findByEmail("existing@example.com")).thenReturn(Optional.of(
                new User("Existing User", "existing@example.com", "+91 9000000000")));

        assertThrows(ResponseStatusException.class, () -> authService.register(request));
        verify(balances, never()).saveUser(any(User.class));
        verify(encoder, never()).encode(anyString());
    }
}
