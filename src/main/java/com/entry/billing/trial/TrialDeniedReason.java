package com.entry.billing.trial;

/** Why a new entrance started without a free trial. */
public enum TrialDeniedReason {
    /** This building entrance (same normalized address) already had a trial. */
    ADDRESS_USED,
    /** The admin (same normalized email) already had a trial for another entrance. */
    PERSON_USED
}
