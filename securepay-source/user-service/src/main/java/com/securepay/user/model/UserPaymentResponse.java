package com.securepay.user.model;

import java.math.BigDecimal;

public class UserPaymentResponse {
    private Long transactionId;
    private String status;
    private String message;
    private BigDecimal fromUserBalance;
    private BigDecimal toUserBalance;
    private String correlationId;

    public UserPaymentResponse() {}
    public UserPaymentResponse(Long transactionId, String status, String message) {
        this.transactionId = transactionId;
        this.status = status;
        this.message = message;
    }
    public UserPaymentResponse(Long transactionId, String status, String message,
                               BigDecimal fromUserBalance, BigDecimal toUserBalance) {
        this(transactionId, status, message);
        this.fromUserBalance = fromUserBalance;
        this.toUserBalance = toUserBalance;
    }
    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public BigDecimal getFromUserBalance() { return fromUserBalance; }
    public void setFromUserBalance(BigDecimal fromUserBalance) { this.fromUserBalance = fromUserBalance; }
    public BigDecimal getToUserBalance() { return toUserBalance; }
    public void setToUserBalance(BigDecimal toUserBalance) { this.toUserBalance = toUserBalance; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
}
