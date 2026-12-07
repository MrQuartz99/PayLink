package com.paylink.accounts;

import java.util.UUID;

/** Public API for looking up customer profiles (needed by payments to build FraudCheckRequest). */
public interface CustomerService {

    CustomerProfile profileOf(UUID customerId);
}
