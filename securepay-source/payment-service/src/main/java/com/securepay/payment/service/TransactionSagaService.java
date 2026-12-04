package com.securepay.payment.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.payment.model.PaymentRequest;
import com.securepay.payment.model.PaymentResponse;
import com.securepay.payment.model.Transaction;
import com.securepay.payment.model.TransactionState;
import com.securepay.payment.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TransactionSagaService {
    private static final Logger logger = LoggerFactory.getLogger(TransactionSagaService.class);
    private final TransactionRepository transactionRepository;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String ledgerUrl;
    private final String notificationUrl;
    private final String internalSecret;
    private final String ledgerUser;
    private final String ledgerPassword;
    private final String notificationUser;
    private final String notificationPassword;

    public TransactionSagaService(TransactionRepository transactionRepository, RestTemplate restTemplate,
                                  ObjectMapper objectMapper, Environment environment) {
        this.transactionRepository = transactionRepository;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.ledgerUrl = environment.getProperty("LEDGER_URL", "http://ledger-service:8080");
        this.notificationUrl = environment.getProperty("NOTIFICATION_URL", "http://notification-service:8080");
        this.internalSecret = environment.getProperty("INTERNAL_SECRET", "secret-key");
        this.ledgerUser = environment.getProperty("LEDGER_USER", "ledger");
        this.ledgerPassword = environment.getProperty("LEDGER_PASSWORD", "ledger-password");
        this.notificationUser = environment.getProperty("NOTIFICATION_USER", "notification");
        this.notificationPassword = environment.getProperty("NOTIFICATION_PASSWORD", "notification-password");
    }

    /** Persist each saga transition separately; never hold a DB transaction over remote HTTP calls. */
    public PaymentResponse processPayment(PaymentRequest request) {
        validateRequest(request);
        String correlationId = request.getCorrelationId();
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = "corr-" + UUID.randomUUID();
            request.setCorrelationId(correlationId);
        }

        Transaction existing = transactionRepository.findByCorrelationId(correlationId).orElse(null);
        if (existing != null) {
            validateIdempotentReplay(existing, request);
            if (isFinalState(existing.getState())) return response(existing, "Idempotent replay returned existing status");
        }

        Transaction tx = existing == null
                ? transactionRepository.save(new Transaction(request.getFromUserId(), request.getToUserId(),
                    request.getAmount().setScale(2), correlationId))
                : existing;

        try {
            if (tx.getState() == TransactionState.REVERSAL_PENDING) {
                reverseDebit(tx);
                return response(tx, "Pending compensation completed");
            }
            if (tx.getState() == TransactionState.DEBIT_PENDING) {
                if (ledgerEntryExists(tx.getId(), tx.getFromUserId(), "DEBIT")) {
                    tx.setState(TransactionState.DEBITED);
                    persist(tx);
                } else {
                    tx.setState(TransactionState.INITIATED);
                    persist(tx);
                }
            }
            if (tx.getState() == TransactionState.CREDIT_PENDING) {
                if (ledgerEntryExists(tx.getId(), tx.getToUserId(), "CREDIT")) {
                    tx.setState(TransactionState.CREDITED);
                    tx.setFailureReason(null);
                    persist(tx);
                } else {
                    tx.setState(TransactionState.DEBITED);
                    persist(tx);
                }
            }
            if (tx.getState() == TransactionState.INITIATED) executeDebit(tx);
            if (tx.getState() == TransactionState.DEBITED) executeCredit(tx);

            if (tx.getState() == TransactionState.CREDITED) {
                notifySuccess(tx);
                PaymentResponse result = new PaymentResponse(tx.getId(), tx.getState().name(),
                        "Payment completed successfully", getBalance(tx.getFromUserId()), getBalance(tx.getToUserId()));
                result.setCorrelationId(correlationId);
                return result;
            }
            if (tx.getState() == TransactionState.REVERSED) {
                return response(tx, "Credit failed; debit was successfully compensated");
            }
            return response(tx, tx.getFailureReason() == null
                    ? "Transaction requires retry or reconciliation" : tx.getFailureReason());
        } catch (Exception ex) {
            logger.error("Saga processing error txnId={} state={} reason={}", tx.getId(), tx.getState(), ex.getMessage(), ex);
            return handleFailure(tx, ex.getMessage());
        }
    }

    private void validateRequest(PaymentRequest request) {
        if (request == null) throw new IllegalArgumentException("Payment request is required");
        if (request.getFromUserId() == null || request.getFromUserId() <= 0
                || request.getToUserId() == null || request.getToUserId() <= 0)
            throw new IllegalArgumentException("Sender and recipient IDs must be positive");
        if (request.getFromUserId().equals(request.getToUserId()))
            throw new IllegalArgumentException("Sender and recipient must be different");
        BigDecimal amount = request.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("Amount must be greater than zero");
        if (amount.scale() > 2) throw new IllegalArgumentException("Amount must have no more than 2 decimal places");
    }

    private void validateIdempotentReplay(Transaction existing, PaymentRequest request) {
        if (!existing.getFromUserId().equals(request.getFromUserId())
                || !existing.getToUserId().equals(request.getToUserId())
                || existing.getAmount().compareTo(request.getAmount()) != 0)
            throw new IllegalArgumentException("Correlation ID has already been used with a different payment payload");
    }

    public String getHistory(Long userId) {
        return transactionRepository.findByFromUserIdOrToUserId(userId, userId).stream()
                .map(tx -> String.format("%d %s %s -> %s %s", tx.getId(), tx.getState(),
                        tx.getFromUserId(), tx.getToUserId(), tx.getAmount().toPlainString()))
                .reduce("", (all, item) -> all + item + "\n");
    }

    private void executeDebit(Transaction tx) {
        try {
            postLedger("/ledger/debit", tx, tx.getFromUserId());
            tx.setState(TransactionState.DEBITED);
            tx.setFailureReason(null);
            persist(tx);
        } catch (Exception debitFailure) {
            // A timeout can occur after the ledger committed. Verify before declaring failure.
            try {
                if (ledgerEntryExists(tx.getId(), tx.getFromUserId(), "DEBIT")) {
                    tx.setState(TransactionState.DEBITED);
                    persist(tx);
                    return;
                }
            } catch (Exception verificationFailure) {
                tx.setState(TransactionState.DEBIT_PENDING);
                tx.setFailureReason("Debit outcome is unknown; reconciliation required");
                persist(tx);
                throw new IllegalStateException(tx.getFailureReason(), verificationFailure);
            }
            throw debitFailure;
        }
    }

    private void executeCredit(Transaction tx) {
        try {
            postLedger("/ledger/credit", tx, tx.getToUserId());
            tx.setState(TransactionState.CREDITED);
            tx.setFailureReason(null);
            persist(tx);
        } catch (Exception creditFailure) {
            // Do not reverse blindly: the credit may have committed before its HTTP response was lost.
            try {
                if (ledgerEntryExists(tx.getId(), tx.getToUserId(), "CREDIT")) {
                    tx.setState(TransactionState.CREDITED);
                    tx.setFailureReason(null);
                    persist(tx);
                    return;
                }
            } catch (Exception verificationFailure) {
                tx.setState(TransactionState.CREDIT_PENDING);
                tx.setFailureReason("Credit outcome is unknown; reconciliation required before compensation");
                persist(tx);
                throw new IllegalStateException(tx.getFailureReason(), verificationFailure);
            }

            tx.setState(TransactionState.REVERSAL_PENDING);
            tx.setFailureReason("Credit failed: " + safeMessage(creditFailure));
            persist(tx);
            reverseDebit(tx);
        }
    }

    private void reverseDebit(Transaction tx) {
        try {
            postLedger("/ledger/reverse", tx, tx.getFromUserId());
            tx.setState(TransactionState.REVERSED);
            tx.setFailureReason("Debit reversed after payment credit failure");
            persist(tx);
            notifyFailure(tx, tx.getFailureReason());
        } catch (Exception reversalFailure) {
            tx.setState(TransactionState.REVERSAL_PENDING);
            tx.setFailureReason("Compensation pending: " + safeMessage(reversalFailure));
            persist(tx);
            throw new IllegalStateException("Payment compensation is pending; retry required", reversalFailure);
        }
    }

    private boolean ledgerEntryExists(Long transactionId, Long userId, String entryType) throws Exception {
        HttpHeaders headers = createLedgerHeaders();
        String body = restTemplate.exchange(URI.create(ledgerUrl + "/ledger/history/" + userId),
                HttpMethod.GET, new HttpEntity<>(headers), String.class).getBody();
        if (body == null || body.isBlank()) return false;
        List<Map<String, Object>> entries = objectMapper.readValue(body,
                new TypeReference<List<Map<String, Object>>>() {});
        return entries.stream().anyMatch(entry ->
                transactionId.equals(new BigDecimal(entry.get("transactionId").toString()).longValue())
                        && entryType.equals(entry.get("entryType").toString()));
    }

    private void postLedger(String path, Transaction tx, Long userId) {
        HttpHeaders headers = createLedgerHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> payload = Map.of("transactionId", tx.getId(), "userId", userId, "amount", tx.getAmount());
        restTemplate.postForObject(URI.create(ledgerUrl + path), new HttpEntity<>(payload, headers), String.class);
    }

    private void notifySuccess(Transaction tx) {
        sendNotification(tx, "Payment completed for transaction " + tx.getId());
    }

    private void notifyFailure(Transaction tx, String reason) {
        sendNotification(tx, "Payment failed: " + reason);
    }

    private void sendNotification(Transaction tx, String message) {
        try {
            HttpHeaders headers = createNotificationHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, Object> payload = Map.of("userId", tx.getFromUserId(), "message", message);
            restTemplate.postForObject(URI.create(notificationUrl + "/notifications"),
                    new HttpEntity<>(payload, headers), String.class);
        } catch (Exception ex) {
            logger.warn("Notification delivery failed txnId={}: {}", tx.getId(), ex.getMessage());
        }
    }

    private PaymentResponse handleFailure(Transaction tx, String reason) {
        if (tx.getState() == TransactionState.REVERSED || tx.getState() == TransactionState.CREDITED
                || tx.getState() == TransactionState.REVERSAL_PENDING
                || tx.getState() == TransactionState.CREDIT_PENDING
                || tx.getState() == TransactionState.DEBIT_PENDING) {
            return response(tx, tx.getFailureReason() == null
                    ? "Payment state retained after processing error" : tx.getFailureReason());
        }
        tx.setState(TransactionState.FAILED);
        tx.setFailureReason(reason == null ? "Unknown processing error" : reason);
        persist(tx);
        notifyFailure(tx, tx.getFailureReason());
        return response(tx, tx.getFailureReason());
    }

    private void persist(Transaction tx) {
        tx.setUpdatedAt(Instant.now());
        transactionRepository.saveAndFlush(tx);
    }

    private PaymentResponse response(Transaction tx, String message) {
        PaymentResponse response = new PaymentResponse(tx.getId(), tx.getState().name(), message);
        response.setCorrelationId(tx.getCorrelationId());
        return response;
    }

    private HttpHeaders createLedgerHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Internal-Secret", internalSecret);
        headers.setBasicAuth(ledgerUser, ledgerPassword);
        return headers;
    }

    private HttpHeaders createNotificationHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Internal-Secret", internalSecret);
        headers.setBasicAuth(notificationUser, notificationPassword);
        return headers;
    }

    private boolean isFinalState(TransactionState state) {
        return state == TransactionState.CREDITED || state == TransactionState.FAILED
                || state == TransactionState.REVERSED;
    }

    private BigDecimal getBalance(Long userId) {
        try {
            HttpHeaders headers = createLedgerHeaders();
            String body = restTemplate.exchange(URI.create(ledgerUrl + "/ledger/history/" + userId),
                    HttpMethod.GET, new HttpEntity<>(headers), String.class).getBody();
            if (body == null || body.isBlank()) return BigDecimal.ZERO.setScale(2);
            List<Map<String, Object>> entries = objectMapper.readValue(body,
                    new TypeReference<List<Map<String, Object>>>() {});
            return entries.stream().map(entry -> new BigDecimal(entry.get("amount").toString()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        } catch (Exception ex) {
            logger.warn("Balance lookup failed for userId={}: {}", userId, ex.getMessage());
            return null;
        }
    }

    private String safeMessage(Exception ex) {
        return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
    }
}
