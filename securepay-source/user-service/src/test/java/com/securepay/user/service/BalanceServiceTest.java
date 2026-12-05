package com.securepay.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.user.exception.ValidationException;
import com.securepay.user.model.User;
import com.securepay.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BalanceServiceTest {
    private UserRepository users;
    private BalanceService balanceService;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        balanceService = new BalanceService(
                mock(RestTemplate.class),
                new ObjectMapper(),
                users,
                mock(Environment.class)
        );
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesNewCustomerWithZeroOpeningBalanceWithoutLedgerDeposit() {
        User customer = new User("Test Customer", "test@example.com", "+919876543210");

        var response = balanceService.saveUser(customer);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(0, response.getBody().getBalance().compareTo(BigDecimal.ZERO));
        verify(users).save(customer);
    }

    @Test
    void rejectsNegativeOpeningBalance() {
        User customer = new User("Test Customer", "test@example.com", "+919876543210");
        customer.setBalance(new BigDecimal("-1.00"));

        assertThrows(ValidationException.class, () -> balanceService.saveUser(customer));
        verify(users, never()).save(any(User.class));
    }
}
