package com.securepay.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.payment.model.PaymentRequest;
import com.securepay.payment.model.PaymentResponse;
import com.securepay.payment.model.Transaction;
import com.securepay.payment.model.TransactionState;
import com.securepay.payment.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TransactionSagaServiceTest {
    private TransactionRepository repository;
    private RestTemplate restTemplate;
    private TransactionSagaService service;

    @BeforeEach
    void setUp() {
        repository = mock(TransactionRepository.class);
        restTemplate = mock(RestTemplate.class);
        Environment environment = mock(Environment.class);
        when(environment.getProperty(anyString(), anyString())).thenAnswer(invocation -> invocation.getArgument(1));
        service = new TransactionSagaService(repository, restTemplate, new ObjectMapper(), environment);
        when(repository.save(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction tx = invocation.getArgument(0);
            if (tx.getId() == null) tx.setId(55L);
            return tx;
        });
        when(repository.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.findByCorrelationId(anyString())).thenReturn(Optional.empty());
        when(restTemplate.exchange(any(URI.class), eq(org.springframework.http.HttpMethod.GET),
                any(HttpEntity.class), eq(String.class))).thenReturn(ResponseEntity.ok("[]"));
    }

    @Test
    void successfulCompensationRemainsReversedAndIsNotOverwrittenAsFailed() {
        when(restTemplate.postForObject(any(URI.class), any(HttpEntity.class), eq(String.class)))
                .thenAnswer(invocation -> {
                    URI uri = invocation.getArgument(0);
                    if (uri.getPath().endsWith("/ledger/credit")) {
                        throw new IllegalStateException("simulated credit failure");
                    }
                    return "OK";
                });

        PaymentResponse response = service.processPayment(request());

        assertEquals("REVERSED", response.getStatus());
        verify(repository, atLeastOnce()).saveAndFlush(argThat(tx -> tx.getState() == TransactionState.REVERSED));
        verify(repository, never()).saveAndFlush(argThat(tx -> tx.getState() == TransactionState.FAILED));
    }

    @Test
    void failedCompensationIsPersistedAsPendingForRetry() {
        when(restTemplate.postForObject(any(URI.class), any(HttpEntity.class), eq(String.class)))
                .thenAnswer(invocation -> {
                    URI uri = invocation.getArgument(0);
                    if (uri.getPath().endsWith("/ledger/credit")
                            || uri.getPath().endsWith("/ledger/reverse")) {
                        throw new IllegalStateException("simulated downstream failure");
                    }
                    return "OK";
                });

        PaymentResponse response = service.processPayment(request());

        assertEquals("REVERSAL_PENDING", response.getStatus());
        assertNotNull(response.getMessage());
        verify(repository, atLeastOnce()).saveAndFlush(argThat(tx ->
                tx.getState() == TransactionState.REVERSAL_PENDING));
    }

    @Test
    void unknownCreditOutcomeIsNotCompensatedBlindly() {
        when(restTemplate.postForObject(any(URI.class), any(HttpEntity.class), eq(String.class)))
                .thenAnswer(invocation -> {
                    URI uri = invocation.getArgument(0);
                    if (uri.getPath().endsWith("/ledger/credit")) {
                        throw new IllegalStateException("credit response lost");
                    }
                    return "OK";
                });
        when(restTemplate.exchange(any(URI.class), eq(org.springframework.http.HttpMethod.GET),
                any(HttpEntity.class), eq(String.class))).thenThrow(new IllegalStateException("ledger unavailable"));

        PaymentResponse response = service.processPayment(request());

        assertEquals("CREDIT_PENDING", response.getStatus());
        verify(restTemplate, never()).postForObject(argThat(uri -> uri.toString().endsWith("/ledger/reverse")),
                any(HttpEntity.class), eq(String.class));
    }

    @Test
    void correlationIdCannotBeReusedForDifferentPaymentPayload() {
        Transaction existing = new Transaction(1L, 2L, new BigDecimal("10.00"), "same-key");
        existing.setId(1L);
        existing.setState(TransactionState.CREDITED);
        when(repository.findByCorrelationId("same-key")).thenReturn(Optional.of(existing));

        PaymentRequest different = request();
        different.setCorrelationId("same-key");
        different.setAmount(new BigDecimal("12.00"));

        assertThrows(IllegalArgumentException.class, () -> service.processPayment(different));
    }

    private PaymentRequest request() {
        PaymentRequest request = new PaymentRequest();
        request.setFromUserId(1L);
        request.setToUserId(2L);
        request.setAmount(new BigDecimal("10.00"));
        request.setCorrelationId("test-key-123");
        return request;
    }
}
