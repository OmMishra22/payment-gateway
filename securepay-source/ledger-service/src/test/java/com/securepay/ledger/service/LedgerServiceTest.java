package com.securepay.ledger.service;

import com.securepay.ledger.exception.ValidationException;
import com.securepay.ledger.model.LedgerEntry;
import com.securepay.ledger.repository.LedgerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LedgerServiceTest {
    private LedgerRepository repository;
    private JdbcTemplate jdbcTemplate;
    private LedgerService service;

    @BeforeEach
    void setUp() {
        repository = mock(LedgerRepository.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        Environment environment = mock(Environment.class);
        when(environment.getProperty("INTERNAL_SECRET", "secret-key")).thenReturn("test-secret");
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), anyString())).thenReturn(1);
        service = new LedgerService(repository, jdbcTemplate, environment);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            for (TransactionSynchronization synchronization :
                    TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void debitRejectsInsufficientFundsWithoutWritingEntry() {
        when(repository.findByTransactionIdAndEntryTypeAndUserId(101L, "DEBIT", 7L))
                .thenReturn(Optional.empty());
        when(repository.calculateBalance(7L)).thenReturn(new BigDecimal("9.99"));

        assertThrows(ValidationException.class, () -> service.debit(Map.of(
                "transactionId", 101L, "userId", 7L, "amount", new BigDecimal("10.00"))));

        verify(repository, never()).save(any(LedgerEntry.class));
    }

    @Test
    void debitIsIdempotentForSameTransactionAndAmount() {
        LedgerEntry existing = new LedgerEntry(101L, 7L, new BigDecimal("-10.00"), "DEBIT");
        when(repository.findByTransactionIdAndEntryTypeAndUserId(101L, "DEBIT", 7L))
                .thenReturn(Optional.of(existing));

        assertDoesNotThrow(() -> service.debit(Map.of(
                "transactionId", 101L, "userId", 7L, "amount", new BigDecimal("10.00"))));

        verify(repository, never()).save(any(LedgerEntry.class));
    }

    @Test
    void debitRejectsIdempotencyKeyReusedWithDifferentAmount() {
        LedgerEntry existing = new LedgerEntry(101L, 7L, new BigDecimal("-10.00"), "DEBIT");
        when(repository.findByTransactionIdAndEntryTypeAndUserId(101L, "DEBIT", 7L))
                .thenReturn(Optional.of(existing));

        assertThrows(ValidationException.class, () -> service.debit(Map.of(
                "transactionId", 101L, "userId", 7L, "amount", new BigDecimal("11.00"))));
        verify(repository, never()).save(any(LedgerEntry.class));
    }

    @Test
    void reversalRequiresOriginalDebitAndMatchingAmount() {
        when(repository.findByTransactionIdAndEntryTypeAndUserId(101L, "REVERSE", 7L))
                .thenReturn(Optional.empty());
        when(repository.findByTransactionIdAndEntryTypeAndUserId(101L, "DEBIT", 7L))
                .thenReturn(Optional.of(new LedgerEntry(101L, 7L, new BigDecimal("-10.00"), "DEBIT")));

        assertThrows(ValidationException.class, () -> service.reverse(Map.of(
                "transactionId", 101L, "userId", 7L, "amount", new BigDecimal("9.00"))));
        verify(repository, never()).save(any(LedgerEntry.class));
    }
}
