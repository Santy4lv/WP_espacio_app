package com.espacio.backend.billing.domain;

public enum EscrowStatus {
    PENDING_PAYMENT,
    HELD,
    REFUNDED_100,
    REFUNDED_TO_WALLET,
    RELEASED,
    DISPUTED,
    VOIDED
}
