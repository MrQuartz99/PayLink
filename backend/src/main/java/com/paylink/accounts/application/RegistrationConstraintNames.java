package com.paylink.accounts.application;

/**
 * Postgres-generated unique-constraint names for the registration race mapping (plan E7). Postgres
 * names an inline {@code UNIQUE} column constraint {@code <table>_<column>_key}; these are the
 * names on {@code accounts.customer} (V5) and {@code accounts.user_account} (V8), verified by
 * {@code RegisterCustomerApiTest}.
 */
final class RegistrationConstraintNames {

    static final String CUSTOMER_PHONE_KEY = "customer_phone_key";
    static final String CUSTOMER_EMAIL_KEY = "customer_email_key";
    static final String USER_ACCOUNT_USERNAME_KEY = "user_account_username_key";

    private RegistrationConstraintNames() {}
}
