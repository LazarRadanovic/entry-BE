package com.entry.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailTokenRepository extends JpaRepository<EmailToken, UUID> {

    @EntityGraph(attributePaths = {"user", "user.entrance"})
    Optional<EmailToken> findByTokenHash(String tokenHash);

    Optional<EmailToken> findFirstByUser_IdAndPurposeOrderByCreatedAtDesc(UUID userId, EmailTokenPurpose purpose);

    /** Only the newest link of a kind works: older unused ones are retired when a new one is sent. */
    @Modifying
    @Query("""
            update EmailToken t set t.usedAt = :now
            where t.user.id = :userId and t.purpose = :purpose and t.usedAt is null""")
    void retireUnused(@Param("userId") UUID userId, @Param("purpose") EmailTokenPurpose purpose,
            @Param("now") Instant now);
}
