package com.paylink.accounts.web;

import com.paylink.accounts.application.CustomerSummaryInfo;
import java.util.UUID;

/** What an agent needs to pay for a customer (FR-17): no email, level or block details. */
public record AgentCustomerDto(UUID id, String fullName, String phone) {

    public static AgentCustomerDto from(CustomerSummaryInfo info) {
        return new AgentCustomerDto(info.id(), info.fullName(), info.phone());
    }
}
