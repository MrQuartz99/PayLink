package com.paylink.accounts.persistence;

import com.paylink.accounts.VerificationLevel;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data repository for {@link CustomerEntity}. */
public interface CustomerJpaRepository extends JpaRepository<CustomerEntity, UUID> {

    Optional<CustomerEntity> findByPhone(String phone);

    Optional<CustomerEntity> findByEmail(String email);

    /**
     * Verification upgrade (FR-2, plan E12): BASIC -> VERIFIED in one UPDATE. Returns 1 when this
     * call performed the upgrade, 0 when the customer was already VERIFIED (or missing). {@code
     * clearAutomatically} drops cached entities so a re-read in the same transaction cannot return
     * the stale BASIC copy.
     */
    @Modifying(clearAutomatically = true)
    @Query(
            "update CustomerEntity c set c.verificationLevel = :verified"
                    + " where c.id = :id and c.verificationLevel = :basic")
    int markVerifiedIfBasic(
            @Param("id") UUID id,
            @Param("verified") VerificationLevel verified,
            @Param("basic") VerificationLevel basic);

    @Modifying(clearAutomatically = true)
    @Query("update CustomerEntity c set c.blockedUntil = :blockedUntil where c.id = :id")
    int updateBlockedUntil(@Param("id") UUID id, @Param("blockedUntil") Instant blockedUntil);

    /**
     * Admin search (FR-2): case-insensitive "contains" on name, phone or email, optional level
     * filter, newest first with {@code id} as the stable tiebreak (plan E16).
     */
    @Query(
            "select c from CustomerEntity c where"
                    + " (lower(c.fullName) like lower(concat('%', :query, '%'))"
                    + " or lower(c.phone) like lower(concat('%', :query, '%'))"
                    + " or lower(c.email) like lower(concat('%', :query, '%')))"
                    + " and (:level is null or c.verificationLevel = :level)"
                    + " order by c.createdAt desc, c.id asc")
    Page<CustomerEntity> search(
            @Param("query") String query,
            @Param("level") VerificationLevel level,
            Pageable pageable);
}
