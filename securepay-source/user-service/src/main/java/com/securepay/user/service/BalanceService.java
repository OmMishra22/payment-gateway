package com.securepay.user.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.user.exception.ValidationException;
import com.securepay.user.model.User;
import com.securepay.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;

@Service
public class BalanceService {
    private static final Logger logger = LoggerFactory.getLogger(BalanceService.class);
    private static final Long SYSTEM_ACCOUNT_ID = 0L;
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final String ledgerServiceUrl;
    private final String ledgerUser;
    private final String ledgerPassword;
    private final String internalSecret;

    public BalanceService(RestTemplate restTemplate, ObjectMapper objectMapper,
                          UserRepository userRepository, Environment environment) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.ledgerServiceUrl = environment.getProperty("LEDGER_URL", "http://ledger-service:8080");
        this.ledgerUser = environment.getProperty("LEDGER_USER", "ledger");
        this.ledgerPassword = environment.getProperty("LEDGER_PASSWORD", "ledger-password");
        this.internalSecret = environment.getProperty("INTERNAL_SECRET", "secret-key");
    }

    public ResponseEntity<User> saveUser(User user) {
        if (user.getBalance() == null) {
            user.setBalance(ZERO);
        }

        // A newly registered customer may have a zero opening balance.
        // Reject negative balances, and validate monetary precision for positive balances.
        if (user.getBalance().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Balance cannot be negative");
        }
        if (user.getBalance().compareTo(BigDecimal.ZERO) > 0) {
            validateMoney(user.getBalance());
        }

        user.setBalance(user.getBalance().setScale(2));
        user.setCreatedAt(System.currentTimeMillis());
        user.setUpdatedAt(System.currentTimeMillis());

        User savedUser = userRepository.save(user);
        if (savedUser.getBalance().compareTo(BigDecimal.ZERO) > 0) {
            performDeposit(savedUser.getId(), savedUser.getBalance(),
                    "Initial balance on account creation");
        }
        return new ResponseEntity<>(savedUser, HttpStatus.CREATED);
    }

    public void performDeposit(Long userId, BigDecimal amount, String description) {
        if (userId == null || userId <= 0) throw new ValidationException("userId must be greater than 0");
        validateMoney(amount);
        Long depositTxnId = -System.nanoTime();
        try {
            callLedger("/ledger/debit", Map.of(
                    "transactionId", depositTxnId, "userId", SYSTEM_ACCOUNT_ID, "amount", amount));
            callLedger("/ledger/credit", Map.of(
                    "transactionId", depositTxnId, "userId", userId, "amount", amount));
            logger.info("Double-entry deposit completed userId={} amount={} description={}",
                    userId, amount, description);
        } catch (Exception ex) {
            logger.error("Deposit ledger operation failed userId={}: {}", userId, ex.getMessage(), ex);
            throw new ValidationException("Failed to process deposit: " + ex.getMessage());
        }
    }

    public BigDecimal calculateBalance(Long userId) {
        if (userId == null || userId <= 0) throw new ValidationException("UserId must be greater than 0");
        return fetchBalance(userId);
    }

    public BigDecimal getSystemAccountBalance() {
        return fetchBalance(SYSTEM_ACCOUNT_ID);
    }

    public boolean hasSufficientBalance(Long userId, BigDecimal amount) {
        validateMoney(amount);
        return calculateBalance(userId).compareTo(amount) >= 0;
    }

    public BalanceSummary getBalanceSummary(Long userId) {
        BalanceSummary summary = new BalanceSummary();
        summary.setUserId(userId);
        summary.setCurrentBalance(calculateBalance(userId));
        summary.setTimestamp(System.currentTimeMillis());
        return summary;
    }

    private BigDecimal fetchBalance(Long userId) {
        try {
            String url = String.format("%s/ledger/history/%d", ledgerServiceUrl, userId);
            String body = restTemplate.exchange(URI.create(url), HttpMethod.GET,
                    new HttpEntity<>(createHeaders()), String.class).getBody();
            if (body == null || body.isBlank()) return ZERO;
            List<Map<String, Object>> entries = objectMapper.readValue(body,
                    new TypeReference<List<Map<String, Object>>>() {});
            return entries.stream()
                    .map(row -> new BigDecimal(row.get("amount").toString()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2);
        } catch (Exception ex) {
            logger.error("Could not calculate ledger balance for userId={}: {}", userId, ex.getMessage(), ex);
            throw new ValidationException("Failed to calculate ledger balance");
        }
    }

    private void callLedger(String path, Map<String, Object> payload) {
        HttpHeaders headers = createHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        restTemplate.postForObject(ledgerServiceUrl + path, new HttpEntity<>(payload, headers), String.class);
    }

    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(ledgerUser, ledgerPassword);
        headers.set("X-Internal-Secret", internalSecret);
        return headers;
    }

    private void validateMoney(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Amount must be greater than zero");
        }
        if (amount.scale() > 2) throw new ValidationException("Amount must have no more than 2 decimal places");
    }

    public static class BalanceSummary {
        private Long userId;
        private BigDecimal currentBalance;
        private Long timestamp;
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public BigDecimal getCurrentBalance() { return currentBalance; }
        public void setCurrentBalance(BigDecimal currentBalance) { this.currentBalance = currentBalance; }
        public Long getTimestamp() { return timestamp; }
        public void setTimestamp(Long timestamp) { this.timestamp = timestamp; }
    }
}
