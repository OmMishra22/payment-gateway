package com.securepay.user.controller;

import com.securepay.user.model.User;
import com.securepay.user.model.UserPaymentRequest;
import com.securepay.user.repository.UserRepository;
import com.securepay.user.service.BalanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserControllerAuthorizationTest {
    private UserRepository users;
    private RestTemplate rest;
    private BalanceService balances;
    private UserController controller;
    private UsernamePasswordAuthenticationToken customer;
    private UsernamePasswordAuthenticationToken owner;
    private UsernamePasswordAuthenticationToken admin;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        rest = mock(RestTemplate.class);
        balances = mock(BalanceService.class);
        controller = new UserController(users, rest, balances);

        User user = new User("Owner", "owner@example.com", "+91 9000000000");
        user.setId(10L);
        when(users.findById(10L)).thenReturn(Optional.of(user));

        customer = new UsernamePasswordAuthenticationToken(
                "customer@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        owner = new UsernamePasswordAuthenticationToken(
                "owner@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        admin = new UsernamePasswordAuthenticationToken(
                "admin@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void customerCannotReadAnotherCustomersProfile() {
        assertThrows(AccessDeniedException.class, () -> controller.getUser(10L, customer));
    }

    @Test
    void customerCannotListAllUsers() {
        assertThrows(AccessDeniedException.class, () -> controller.getAllUsers(customer));
        verify(users, never()).findAll();
    }

    @Test
    void customerCanReadOwnProfile() {
        assertEquals("owner@example.com", controller.getUser(10L, owner).getBody().getEmail());
    }

    @Test
    void adminCanListAllUsers() {
        when(users.findAll()).thenReturn(List.of());
        assertNotNull(controller.getAllUsers(admin).getBody());
        verify(users).findAll();
    }

    @Test
    void adminCanReadAnotherCustomersProfile() {
        assertEquals("owner@example.com", controller.getUser(10L, admin).getBody().getEmail());
    }

    @Test
    void customerCannotReadAnotherCustomersBalance() {
        assertThrows(AccessDeniedException.class, () -> controller.getUserBalance(10L, customer));
        verify(balances, never()).calculateBalance(anyLong());
    }

    @Test
    void customerCanReadOwnBalance() {
        when(balances.calculateBalance(10L)).thenReturn(new BigDecimal("125.00"));
        assertEquals(new BigDecimal("125.00"),
                controller.getUserBalance(10L, owner).getBody().get("balance"));
        verify(balances).calculateBalance(10L);
    }

    @Test
    void customerCannotInitiatePaymentFromAnotherCustomersAccount() {
        UserPaymentRequest request = new UserPaymentRequest();
        request.setToUserId(20L);
        request.setAmount(new BigDecimal("10.00"));

        assertThrows(AccessDeniedException.class,
                () -> controller.initiatePayment(10L, request, customer));
        verify(rest, never()).postForObject(any(java.net.URI.class), any(), eq(
                com.securepay.user.model.UserPaymentResponse.class));
        verify(balances, never()).calculateBalance(anyLong());
    }

    @Test
    void customerCannotReadAnotherCustomersPaymentHistory() {
        assertThrows(AccessDeniedException.class, () -> controller.getPaymentHistory(10L, customer));
        verify(rest, never()).exchange(any(java.net.URI.class), any(), any(),
                eq(String.class));
    }
}
