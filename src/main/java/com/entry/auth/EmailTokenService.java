package com.entry.auth;

import com.entry.common.config.AppProperties;
import com.entry.common.exception.ApiException;
import com.entry.user.User;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues and redeems the one-time tokens behind "confirm your email" and "reset your password" links. */
@Service
@RequiredArgsConstructor
public class EmailTokenService {

    private final EmailTokenRepository tokens;
    private final AppProperties props;
    private final SecureRandom random = new SecureRandom();

    /** Creates a new token (retiring older unused ones of the same kind) and returns the raw value for the link. */
    @Transactional
    public String issue(User user, EmailTokenPurpose purpose) {
        Instant now = Instant.now();
        tokens.retireUnused(user.getId(), purpose, now);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new EmailToken(user, purpose, RefreshTokenService.hash(raw), now.plus(ttl(purpose))));
        return raw;
    }

    /** True if a link of this kind was sent within the resend cooldown (stops email flooding). */
    @Transactional(readOnly = true)
    public boolean sentRecently(User user, EmailTokenPurpose purpose) {
        Instant cutoff = Instant.now().minus(props.mail().resendCooldown());
        return tokens.findFirstByUser_IdAndPurposeOrderByCreatedAtDesc(user.getId(), purpose)
                .map(t -> t.getCreatedAt().isAfter(cutoff))
                .orElse(false);
    }

    /** Marks the token used and returns its owner (with the entrance loaded). */
    @Transactional
    public User consume(String raw, EmailTokenPurpose purpose) {
        Instant now = Instant.now();
        EmailToken token = tokens.findByTokenHash(RefreshTokenService.hash(raw.trim()))
                .filter(t -> t.getPurpose() == purpose && t.isUsable(now))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is invalid or has expired"));
        token.setUsedAt(now);
        return token.getUser();
    }

    private Duration ttl(EmailTokenPurpose purpose) {
        return switch (purpose) {
            case VERIFY_EMAIL -> props.mail().verifyTokenTtl();
            case RESET_PASSWORD -> props.mail().resetTokenTtl();
        };
    }
}
