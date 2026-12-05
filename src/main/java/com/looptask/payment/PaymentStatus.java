package com.looptask.payment;

/**
 * Dual-confirmation settlement status for a project payment record.
 */
public enum PaymentStatus {
    UNPAID,
    PARTIALLY_PAID,
    MARKED_PAID_BY_CREATOR,
    CONFIRMED_BY_BOTH,
    DISPUTED
}
