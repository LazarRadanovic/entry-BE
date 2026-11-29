package com.entry.entrance;

import com.entry.billing.trial.TrialDeniedReason;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "entrance")
@Getter
@Setter
@NoArgsConstructor
public class Entrance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    /** Display address, e.g. "Beogradska 12, Beograd". */
    @Column(nullable = false, length = 200)
    private String address;

    // Structured address; null for entrances created before it existed.
    @Column(length = 100)
    private String street;

    @Column(name = "house_number", length = 20)
    private String houseNumber;

    @Column(name = "entrance_number", length = 10)
    private String entranceNumber;

    @Column(length = 60)
    private String city;

    /** {@link com.entry.billing.trial.AddressKey} of the structured address. */
    @Column(name = "address_key", length = 300)
    private String addressKey;

    @Column(name = "invite_code", nullable = false, unique = true, length = 16)
    private String inviteCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    // ---- billing (see com.entry.billing) ----

    /** End of the free trial every new entrance gets. */
    @Column(name = "trial_ends_at", nullable = false)
    private Instant trialEndsAt;

    /** Null until the admin confirms their email; the trial is granted or refused then (TrialService). */
    @Column(name = "trial_decided_at")
    private Instant trialDecidedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "trial_denied_reason", length = 20)
    private TrialDeniedReason trialDeniedReason;

    @Column(name = "stripe_customer_id", unique = true, length = 100)
    private String stripeCustomerId;

    @Column(name = "stripe_subscription_id", unique = true, length = 100)
    private String stripeSubscriptionId;

    /** Raw Stripe subscription status (active, trialing, past_due, canceled, ...), null before subscribing. */
    @Column(name = "subscription_status", length = 30)
    private String subscriptionStatus;

    @Column(name = "current_period_end")
    private Instant currentPeriodEnd;

    @Column(name = "cancel_at_period_end", nullable = false)
    private boolean cancelAtPeriodEnd;

    public Entrance(String name, String address, String inviteCode, Instant trialEndsAt) {
        this.name = name;
        this.address = address;
        this.inviteCode = inviteCode;
        this.trialEndsAt = trialEndsAt;
    }
}
