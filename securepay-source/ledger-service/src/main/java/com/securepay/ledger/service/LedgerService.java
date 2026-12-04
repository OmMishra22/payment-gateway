package com.securepay.ledger.service;

import com.securepay.ledger.exception.UnauthorizedException;
import com.securepay.ledger.exception.ValidationException;
import com.securepay.ledger.model.LedgerEntry;
import com.securepay.ledger.repository.LedgerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class LedgerService {
    private static final Logger logger = LoggerFactory.getLogger(LedgerService.class);
    private static final Long SYSTEM_ACCOUNT_ID = 0L;

    private final LedgerRepository ledgerRepository;
    private final JdbcTemplate jdbcTemplate;
    private final String internalSecret;

    public LedgerService(LedgerRepository ledgerRepository, JdbcTemplate jdbcTemplate,
                         org.springframework.core.env.Environment environment) {
        this.ledgerRepository = ledgerRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.internalSecret = environment.getProperty("INTERNAL_SECRET", "secret-key");
    }

    public void validateSecret(String secret) {
        if (secret == null || !internalSecret.equals(secret)) {
            logger.warn("Invalid internal secret received");
            throw new UnauthorizedException("Invalid internal secret");
        }
    }

    @Transactional
    public void debit(Map<String, Object> payload) {
        validatePayload(payload);
        Long transactionId = extractLong(payload, "transactionId");
        Long userId = extractLong(payload, "userId");
        BigDecimal amount = extractAmount(payload);
        if (userId < 0) throw new ValidationException("userId cannot be negative");

        withAccountLock(userId, () -> {
            LedgerEntry existing = findEntry(transactionId, "DEBIT", userId);
            if (existing != null) {
                ensureSameAmount(existing, amount, "DEBIT");
                return;
            }
            if (!SYSTEM_ACCOUNT_ID.equals(userId)) {
                BigDecimal available = ledgerRepository.calculateBalance(userId);
                if (available.compareTo(amount) < 0) {
                    throw new ValidationException("Insufficient funds; available=" + available
                            + "; requested=" + amount);
                }
            }
            ledgerRepository.save(new LedgerEntry(transactionId, userId, amount.negate(), "DEBIT"));
        });
    }

    @Transactional
    public void credit(Map<String, Object> payload) {
        validatePayload(payload);
        Long transactionId = extractLong(payload, "transactionId");
        Long userId = extractLong(payload, "userId");
        BigDecimal amount = extractAmount(payload);
        if (userId < 0) throw new ValidationException("userId cannot be negative");

        withAccountLock(userId, () -> {
            LedgerEntry existing = findEntry(transactionId, "CREDIT", userId);
            if (existing != null) {
                ensureSameAmount(existing, amount, "CREDIT");
                return;
            }
            ledgerRepository.save(new LedgerEntry(transactionId, userId, amount, "CREDIT"));
        });
    }

    @Transactional
    public void reverse(Map<String, Object> payload) {
        validatePayload(payload);
        Long transactionId = extractLong(payload, "transactionId");
        Long userId = extractLong(payload, "userId");
        BigDecimal amount = extractAmount(payload);
        if (userId < 0) throw new ValidationException("userId cannot be negative");

        withAccountLock(userId, () -> {
            LedgerEntry existingReverse = findEntry(transactionId, "REVERSE", userId);
            if (existingReverse != null) {
                ensureSameAmount(existingReverse, amount, "REVERSE");
                return;
            }
            LedgerEntry originalDebit = findEntry(transactionId, "DEBIT", userId);
            if (originalDebit == null) throw new ValidationException("Cannot reverse: original debit not found");
            if (originalDebit.getAmount().abs().compareTo(amount) != 0) {
                throw new ValidationException("Reversal amount must match the original debit");
            }
            ledgerRepository.save(new LedgerEntry(transactionId, userId, amount, "REVERSE"));
        });
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getHistory(Long userId) {
        if (userId == null || userId < 0) throw new ValidationException("userId cannot be negative");
        return ledgerRepository.findByUserId(userId);
    }

    private LedgerEntry findEntry(Long transactionId, String type, Long userId) {
        return ledgerRepository.findByTransactionIdAndEntryTypeAndUserId(transactionId, type, userId)
                .orElse(null);
    }

    private void validatePayload(Map<String, Object> payload) {
        if (payload == null) throw new ValidationException("Payload cannot be null");
    }

    private Long extractLong(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (!(value instanceof Number)) throw new ValidationException(key + " must be a valid number");
        try {
            return new BigDecimal(value.toString()).longValueExact();
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new ValidationException(key + " must be a whole number");
        }
    }

    private BigDecimal extractAmount(Map<String, Object> payload) {
        Object value = payload.get("amount");
        if (!(value instanceof Number)) throw new ValidationException("amount must be a valid number");
        final BigDecimal amount;
        try {
            amount = new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            throw new ValidationException("amount must be a valid decimal number");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) throw new ValidationException("amount must be greater than 0");
        if (amount.scale() > 2) throw new ValidationException("amount must have no more than 2 decimal places");
        return amount.setScale(2);
    }

    private void ensureSameAmount(LedgerEntry existing, BigDecimal requested, String type) {
        if (existing.getAmount().abs().compareTo(requested) != 0) {
            throw new ValidationException("Idempotency conflict: " + type
                    + " exists for this transaction with a different amount");
        }
    }

    /**
     * MySQL named locks serialize mutations for a user even when that account has no
     * ledger rows yet. Release only after the Spring transaction commits/rolls back;
     * releasing before commit would allow another debit to observe a stale balance.
     */
    private void withAccountLock(Long userId, Runnable operation) {
        String lockName = "securepay:ledger:" + userId;
        Integer acquired = jdbcTemplate.queryForObject("SELECT GET_LOCK(?, 10)", Integer.class, lockName);
        if (acquired == null || acquired != 1) {
            throw new ValidationException("Could not acquire ledger account lock; retry the request");
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            jdbcTemplate.queryForObject("SELECT RELEASE_LOCK(?)", Integer.class, lockName);
            throw new IllegalStateException("Ledger account lock requires an active transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                try {
                    jdbcTemplate.queryForObject("SELECT RELEASE_LOCK(?)", Integer.class, lockName);
                } catch (Exception ex) {
                    logger.error("Could not release MySQL account lock {}", lockName, ex);
                }
            }
        });
        operation.run();
    }
}
