package com.paylink.accounts.application;

import com.paylink.accounts.persistence.AgentJpaRepository;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.StaffUserJpaRepository;
import com.paylink.accounts.persistence.UserAccountEntity;
import com.paylink.accounts.persistence.UserAccountJpaRepository;
import com.paylink.shared.security.PayLinkUser;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads logins from {@code accounts.user_account} for Spring Security (plan E4). The display name
 * comes from the subject row behind the login: customer full name, agent shop name, or staff full
 * name, chosen by role.
 */
@Service
public class AccountUserDetailsService implements UserDetailsService {

    private final UserAccountJpaRepository userAccountRepository;
    private final CustomerJpaRepository customerRepository;
    private final AgentJpaRepository agentRepository;
    private final StaffUserJpaRepository staffUserRepository;

    public AccountUserDetailsService(
            UserAccountJpaRepository userAccountRepository,
            CustomerJpaRepository customerRepository,
            AgentJpaRepository agentRepository,
            StaffUserJpaRepository staffUserRepository) {
        this.userAccountRepository = userAccountRepository;
        this.customerRepository = customerRepository;
        this.agentRepository = agentRepository;
        this.staffUserRepository = staffUserRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        UserAccountEntity account =
                userAccountRepository
                        .findByUsername(username)
                        .orElseThrow(
                                () -> new UsernameNotFoundException("User not found: " + username));
        return new PayLinkUser(
                account.getSubjectId(),
                account.getUsername(),
                account.getPasswordHash(),
                account.getRole(),
                displayNameOf(account));
    }

    private String displayNameOf(UserAccountEntity account) {
        // The subject row always exists for a login we created ourselves; fall back to the
        // username if it somehow does not, so authentication never fails on a display name.
        return switch (account.getRole()) {
            case "CUSTOMER" ->
                    customerRepository
                            .findById(account.getSubjectId())
                            .map(customer -> customer.getFullName())
                            .orElse(account.getUsername());
            case "AGENT" ->
                    agentRepository
                            .findById(account.getSubjectId())
                            .map(agent -> agent.getShopName())
                            .orElse(account.getUsername());
            case "ADMIN", "SUPPORT" ->
                    staffUserRepository
                            .findById(account.getSubjectId())
                            .map(staff -> staff.getFullName())
                            .orElse(account.getUsername());
            default -> account.getUsername();
        };
    }
}
