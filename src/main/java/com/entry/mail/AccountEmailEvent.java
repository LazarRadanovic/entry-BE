package com.entry.mail;

import com.entry.auth.EmailTokenPurpose;

/** Published inside the transaction that issued {@code token}; the email goes out after commit. */
public record AccountEmailEvent(String to, String firstName, EmailTokenPurpose purpose, String token) {
}
