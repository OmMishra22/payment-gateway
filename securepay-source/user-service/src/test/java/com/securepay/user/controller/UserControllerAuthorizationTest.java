package com.securepay.user.controller;

import com.securepay.user.model.User;
import com.securepay.user.repository.UserRepository;
import com.securepay.user.service.BalanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserControllerAuthorizationTest {
    private UserRepository users;
    private UserController controller;
    private UsernamePasswordAuthenticationToken customer;
    private UsernamePasswordAuthenticationToken admin;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        controller = new UserController(users, mock(RestTemplate.class), mock(BalanceService.class));

        User owner = new User("Owner", "owner@example.com", "+91 9000000000");
        owner.setId(10L);
        when(users.findById(10L)).thenReturn(Optional.of(owner));

        customer = new UsernamePasswordAuthenticationToken(
                "customer@example.com", null,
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
        var ownAuth = new UsernamePasswordAuthenticationToken(
                "owner@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        assertEquals("owner@example.com", controller.getUser(10L, ownAuth).getBody().getEmail());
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
}
