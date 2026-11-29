package com.entry.billing.trial;

import com.entry.common.config.AppProperties;
import com.entry.common.util.Hashing;
import com.entry.entrance.Entrance;
import com.entry.user.Role;
import com.entry.user.User;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One free trial per building entrance and per person. Decided when the admin who created the entrance
 * confirms their email (before that nobody can use the entrance), so abandoned sign-ups claim nothing.
 * Claims live in {@code trial_claim}, which outlives deleted entrances; the unique (kind, key_hash)
 * constraint makes parallel sign-ups for one address safe: only one insert wins.
 * Claims are recorded even while billing is off, so turning Stripe on later stays consistent.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TrialService {

    private final JdbcTemplate jdbc;
    private final AppProperties props;

    @Transactional
    public void decideOnEmailConfirmed(User user) {
        Entrance entrance = user.getEntrance();
        if (user.getRole() != Role.ENTRANCE_ADMIN || entrance.getTrialDecidedAt() != null) {
            return;
        }
        Instant now = Instant.now();
        TrialDeniedReason denied = null;

        UUID addressClaim = null;
        if (entrance.getAddressKey() != null) {
            addressClaim = claim("ADDRESS", entrance.getAddressKey(), entrance.getId());
            if (addressClaim == null) {
                denied = TrialDeniedReason.ADDRESS_USED;
            }
        }
        if (denied == null && claim("PERSON", PersonKey.of(user.getEmail()), entrance.getId()) == null) {
            denied = TrialDeniedReason.PERSON_USED;
            if (addressClaim != null) {
                // no trial was given, so the address keeps its trial
                jdbc.update("DELETE FROM trial_claim WHERE id = ?", addressClaim);
            }
        }

        if (denied == null) {
            // the trial starts now, when the entrance becomes usable
            entrance.setTrialEndsAt(now.plus(Duration.ofDays(props.billing().trialDays())));
        } else {
            entrance.setTrialEndsAt(now);
            entrance.setTrialDeniedReason(denied);
            log.info("Entrance {} starts without a trial: {}", entrance.getId(), denied);
        }
        entrance.setTrialDecidedAt(now);
    }

    /** @return the new claim's id, or null if this key was already claimed */
    private UUID claim(String kind, String key, UUID entranceId) {
        List<UUID> ids = jdbc.queryForList("""
                INSERT INTO trial_claim (kind, key_hash, entrance_id) VALUES (?, ?, ?)
                ON CONFLICT (kind, key_hash) DO NOTHING
                RETURNING id""", UUID.class, kind, Hashing.sha256(key), entranceId);
        return ids.isEmpty() ? null : ids.getFirst();
    }
}
