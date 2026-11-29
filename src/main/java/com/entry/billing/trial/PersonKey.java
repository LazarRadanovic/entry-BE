package com.entry.billing.trial;

import java.util.Locale;
import java.util.Set;

/**
 * Normalized email of a person, so aliases of one mailbox match: "+tag" is dropped for every provider,
 * and for Gmail the dots too ({@code A.B+x@googlemail.com} -> {@code ab@gmail.com}).
 */
public final class PersonKey {

    private static final Set<String> GMAIL = Set.of("gmail.com", "googlemail.com");

    private PersonKey() {
    }

    public static String of(String email) {
        String value = email.trim().toLowerCase(Locale.ROOT);
        int at = value.lastIndexOf('@');
        if (at <= 0) {
            return value;
        }
        String local = value.substring(0, at);
        String domain = value.substring(at + 1);
        int plus = local.indexOf('+');
        if (plus > 0) {
            local = local.substring(0, plus);
        }
        if (GMAIL.contains(domain)) {
            local = local.replace(".", "");
            domain = "gmail.com";
        }
        return local + "@" + domain;
    }
}
