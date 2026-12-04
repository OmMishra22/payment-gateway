package com.securepay.user.model;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public class UserPaymentRequest {
    @NotNull(message = "toUserId is required")
    @Positive(message = "toUserId must be greater than 0")
    private Long toUserId;
    @NotNull(message = "amount is required")
    @DecimalMin(value = "0.01", message = "amount must be greater than 0")
    @DecimalMax(value = "999999.99", message = "amount cannot exceed 999999.99")
    @Digits(integer = 6, fraction = 2, message = "amount must have at most 2 decimal places")
    private BigDecimal amount;
    @Size(min = 5, max = 64, message = "correlationId must be between 5 and 64 characters")
    private String correlationId;
    private Long fromUserId;

    public UserPaymentRequest() {}
    public Long getFromUserId() { return fromUserId; }
    public void setFromUserId(Long fromUserId) { this.fromUserId = fromUserId; }
    public Long getToUserId() { return toUserId; }
    public void setToUserId(Long toUserId) { this.toUserId = toUserId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
}
