package com.securepay.payment.model;

public enum TransactionState {
    INITIATED,
    DEBIT_PENDING,
    DEBITED,
    CREDIT_PENDING,
    CREDITED,
    FAILED,
    REVERSAL_PENDING,
    REVERSED
}
