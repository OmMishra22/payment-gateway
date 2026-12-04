package com.securepay.user.controller;

import com.securepay.user.exception.ResourceNotFoundException;
import com.securepay.user.exception.ValidationException;
import com.securepay.user.model.DepositRequest;
import com.securepay.user.model.User;
import com.securepay.user.model.UserPaymentRequest;
import com.securepay.user.model.UserPaymentResponse;
import com.securepay.user.repository.UserRepository;
import com.securepay.user.service.BalanceService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/users")
public class UserController {
    private final UserRepository userRepository;
    private final RestTemplate restTemplate;
    private final BalanceService balanceService;

    public UserController(UserRepository userRepository, RestTemplate restTemplate, BalanceService balanceService) {
        this.userRepository = userRepository;
        this.restTemplate = restTemplate;
        this.balanceService = balanceService;
    }

    @PostMapping
    public ResponseEntity<User> createUser(@Valid @RequestBody User user) {
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new ValidationException("User with email " + user.getEmail() + " already exists");
        }
        return balanceService.saveUser(user);
    }

    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        return ResponseEntity.ok(userRepository.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<User> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id)));
    }

    @GetMapping("/{id}/balance")
    public ResponseEntity<Map<String, Object>> getUserBalance(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        BigDecimal balance = balanceService.calculateBalance(id);
        Map<String, Object> response = new HashMap<>();
        response.put("userId", id);
        response.put("name", user.getName());
        response.put("email", user.getEmail());
        response.put("balance", balance);
        response.put("timestamp", System.currentTimeMillis());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<Map<String, Object>> depositFunds(@PathVariable Long id,
                                                              @Valid @RequestBody DepositRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        String description = request.getDescription();
        if (description == null || description.isBlank()) description = "Manual deposit";

        balanceService.performDeposit(id, request.getAmount(), description);
        BigDecimal newBalance = balanceService.calculateBalance(id);

        Map<String, Object> response = new HashMap<>();
        response.put("userId", id);
        response.put("name", user.getName());
        response.put("depositAmount", request.getAmount());
        response.put("description", description);
        response.put("newBalance", newBalance);
        response.put("message", "Deposit successful");
        response.put("timestamp", System.currentTimeMillis());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/system/balance")
    public ResponseEntity<Map<String, Object>> getSystemBalance() {
        BigDecimal systemBalance = balanceService.getSystemAccountBalance();
        Map<String, Object> response = new HashMap<>();
        response.put("systemAccountId", 0);
        response.put("systemBalance", systemBalance);
        response.put("totalPlatformDeposits", systemBalance.abs());
        response.put("description", "SYSTEM account balance represents total platform liability. "
                + "Its absolute value equals the total money deposited across all users.");
        response.put("timestamp", System.currentTimeMillis());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/payments")
    public ResponseEntity<UserPaymentResponse> initiatePayment(@PathVariable Long id,
                                                                 @Valid @RequestBody UserPaymentRequest request) {
        userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        request.setFromUserId(id);

        userRepository.findById(request.getToUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Recipient user not found with ID: " + request.getToUserId()));

        // This is an early user-facing check only. The ledger service repeats the
        // check under an account-level database lock to prevent concurrent overdrafts.
        BigDecimal currentBalance = balanceService.calculateBalance(id);
        if (currentBalance.compareTo(request.getAmount()) < 0) {
            throw new ValidationException("Insufficient balance. Current balance: " + currentBalance
                    + ", Required: " + request.getAmount());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBasicAuth("payment", "payment-password");
        HttpEntity<UserPaymentRequest> entity = new HttpEntity<>(request, headers);
        UserPaymentResponse response = restTemplate.postForObject(
                URI.create("http://payment-service:8080/payments"), entity, UserPaymentResponse.class);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<String> getPaymentHistory(@PathVariable Long id) {
        userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        String url = String.format("http://payment-service:8080/payments/history/%d", id);
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("payment", "payment-password");
        String history = restTemplate.exchange(URI.create(url), HttpMethod.GET,
                new HttpEntity<>(headers), String.class).getBody();
        return ResponseEntity.ok(history);
    }
}
