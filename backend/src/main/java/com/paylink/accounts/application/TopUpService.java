package com.paylink.accounts.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletBalance;
import com.paylink.accounts.WalletService;
import com.paylink.accounts.domain.CardCharger;
import com.paylink.accounts.domain.TopUpPolicy;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.TopUpEntity;
import com.paylink.accounts.persistence.TopUpJpaRepository;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Top-up use case (FR-4, plan E10): idempotent simulated-card top-up. The wallet row is locked
 * first, so concurrent requests with the same idempotency key serialise: the second one sees the
 * first one's {@code top_up} row and replays its result instead of crediting twice. Successful
 * top-ups credit through {@link WalletService} (which publishes {@code MoneyMoved}, plan E11);
 * declined or rejected top-ups store nothing.
 */
@Service
public class TopUpService {

    private static final DateTimeFormatter REFERENCE_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final CustomerJpaRepository customerRepository;
    private final WalletRepository walletRepository;
    private final TopUpJpaRepository topUpRepository;
    private final WalletService walletService;
    private final CardCharger cardCharger;
    private final AccountsProperties accountsProperties;
    private final Clock clock;
    private final TopUpPolicy topUpPolicy = new TopUpPolicy();

    public TopUpService(
            CustomerJpaRepository customerRepository,
            WalletRepository walletRepository,
            TopUpJpaRepository topUpRepository,
            WalletService walletService,
            CardCharger cardCharger,
            AccountsProperties accountsProperties,
            Clock clock) {
        this.customerRepository = customerRepository;
        this.walletRepository = walletRepository;
        this.topUpRepository = topUpRepository;
        this.walletService = walletService;
        this.cardCharger = cardCharger;
        this.accountsProperties = accountsProperties;
        this.clock = clock;
    }

    @Transactional
    public WalletSummaryInfo topUp(UUID customerId, String idempotencyKey, Money amount) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        CustomerEntity customer =
                customerRepository
                        .findById(customerId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "CUSTOMER_NOT_FOUND",
                                                "Customer not found: " + customerId));
        UUID walletId =
                walletRepository
                        .walletIdOfOwner(customerId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "WALLET_NOT_FOUND",
                                                "Wallet not found for customer " + customerId));
        if (!walletRepository.lockWallet(walletId)) {
            throw new NotFoundException("WALLET_NOT_FOUND", "Wallet not found: " + walletId);
        }
        Optional<TopUpEntity> existing =
                topUpRepository.findByWalletIdAndIdempotencyKey(walletId, idempotencyKey);
        if (existing.isPresent()) {
            TopUpEntity previous = existing.get();
            if (!Money.of(previous.getAmount()).equals(amount)) {
                throw new ConflictException(
                        "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency key already used with a different amount: " + idempotencyKey);
            }
            return outcome(walletId, customer); // replay: same result, no second credit
        }
        topUpPolicy.validate(
                amount,
                Money.of(accountsProperties.topUpMin()),
                Money.of(accountsProperties.topUpMax()),
                customer.getBlockedUntil(),
                Instant.now(clock));
        if (!cardCharger.charge(amount)) {
            throw new BusinessRuleException(
                    "TOP_UP_DECLINED", "Simulated card declined amount " + amount);
        }
        UUID topUpId = UUID.randomUUID();
        String reference =
                "TOP-"
                        + REFERENCE_DATE.format(Instant.now(clock))
                        + "-"
                        + topUpId.toString().substring(0, 8);
        walletService.credit(walletId, amount, LedgerEntryType.TOP_UP, reference);
        topUpRepository.saveAndFlush(
                new TopUpEntity(
                        topUpId,
                        walletId,
                        idempotencyKey,
                        amount.amount(),
                        reference,
                        Instant.now(clock)));
        return outcome(walletId, customer);
    }

    private WalletSummaryInfo outcome(UUID walletId, CustomerEntity customer) {
        var wallet = walletRepository.balances(walletId);
        return new WalletSummaryInfo(
                new WalletBalance(wallet.walletId(), wallet.available(), wallet.held()),
                customer.getVerificationLevel());
    }
}
