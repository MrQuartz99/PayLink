package com.paylink.accounts.application;

import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.accounts.domain.WalletRepository;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal use case (plan D11): opens the wallet for an owner. Not part of the public {@code
 * accounts} API - only code inside this module (registration, #31) calls it. Opening is idempotent
 * per owner: a second call returns the wallet that already exists.
 */
@Service
public class WalletOpening {

    private final WalletRepository walletRepository;

    public WalletOpening(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    /** Returns the owner's wallet id, creating the wallet when the owner has none yet. */
    @Transactional
    public UUID open(UUID ownerId, WalletOwnerType type) {
        var existing = walletRepository.walletIdOfOwner(ownerId);
        if (existing.isPresent()) {
            return existing.get();
        }
        try {
            return walletRepository.openWallet(ownerId, type);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent open for the same owner: the unique owner_id
            // constraint rejected our insert, so just return the winner's wallet.
            return walletRepository.walletIdOfOwner(ownerId).orElseThrow(() -> e);
        }
    }
}
