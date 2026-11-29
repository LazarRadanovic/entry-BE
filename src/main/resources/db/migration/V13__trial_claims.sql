-- One free trial per building address and per person (admin email). See com.entry.billing.trial.

-- Structured address of new entrances (old rows keep only the free-text "address").
ALTER TABLE entrance ADD COLUMN street          VARCHAR(100);
ALTER TABLE entrance ADD COLUMN house_number    VARCHAR(20);
ALTER TABLE entrance ADD COLUMN entrance_number VARCHAR(10);
ALTER TABLE entrance ADD COLUMN city            VARCHAR(60);
-- Normalized address (AddressKey), kept to spot look-alike entrances later.
ALTER TABLE entrance ADD COLUMN address_key     VARCHAR(300);
-- Null while the admin has not confirmed their email: the trial is decided then.
ALTER TABLE entrance ADD COLUMN trial_decided_at    TIMESTAMPTZ;
ALTER TABLE entrance ADD COLUMN trial_denied_reason VARCHAR(20)
    CHECK (trial_denied_reason IN ('ADDRESS_USED', 'PERSON_USED'));
UPDATE entrance SET trial_decided_at = created_at;

-- Survives deleted entrances and accounts on purpose (no foreign keys). Only hashes are stored.
CREATE TABLE trial_claim (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    kind        VARCHAR(10) NOT NULL CHECK (kind IN ('ADDRESS', 'PERSON')),
    key_hash    VARCHAR(64) NOT NULL,
    entrance_id UUID,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (kind, key_hash)
);
