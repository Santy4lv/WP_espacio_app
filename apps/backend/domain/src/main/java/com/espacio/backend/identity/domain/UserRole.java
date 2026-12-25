package com.espacio.backend.identity.domain;

/**
 * Canonical role model for ESPACIO user accounts.
 * Public self-registration only permits {@link #TENANT} and {@link #LANDLORD}.
 */
public enum UserRole {
    TENANT,
    LANDLORD,
    ADMIN;

    public boolean isAllowedForSelfRegistration() {
        return this == TENANT || this == LANDLORD;
    }
}
