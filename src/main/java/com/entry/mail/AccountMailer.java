package com.entry.mail;

import com.entry.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Sends verification and password-reset emails after the transaction commits, on a background thread,
 * so a slow SMTP server never holds up the request. The app does not know the reader's language,
 * so each email is in Serbian with an English copy below.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountMailer {

    private final MailGateway mail;
    private final AppProperties props;

    @Async
    @TransactionalEventListener
    public void on(AccountEmailEvent e) {
        try {
            switch (e.purpose()) {
                case VERIFY_EMAIL -> mail.send(e.to(), "Potvrdite imejl / Confirm your email – Entry", """
                        Zdravo %1$s,

                        potvrdite svoju imejl adresu klikom na link:
                        %2$s

                        Link važi %3$d h. Ako niste napravili nalog na Entry, zanemarite ovu poruku.

                        ---

                        Hi %1$s,

                        please confirm your email address by opening this link:
                        %2$s

                        The link is valid for %3$d hours. If you did not create an Entry account, ignore this email.
                        """.formatted(e.firstName(), link("/verify-email", e.token()),
                        props.mail().verifyTokenTtl().toHours()));
                case RESET_PASSWORD -> mail.send(e.to(), "Nova lozinka / Reset your password – Entry", """
                        Zdravo %1$s,

                        za postavljanje nove lozinke otvorite link:
                        %2$s

                        Link važi %3$d min. Ako niste tražili novu lozinku, zanemarite ovu poruku.

                        ---

                        Hi %1$s,

                        to choose a new password, open this link:
                        %2$s

                        The link is valid for %3$d minutes. If you did not ask for this, ignore this email.
                        """.formatted(e.firstName(), link("/reset-password", e.token()),
                        props.mail().resetTokenTtl().toMinutes()));
            }
        } catch (RuntimeException ex) {
            log.error("Could not send {} email to {}", e.purpose(), e.to(), ex);
        }
    }

    private String link(String path, String token) {
        return UriComponentsBuilder.fromUriString(props.billing().appUrl())
                .path(path)
                .queryParam("token", token)
                .build()
                .toUriString();
    }
}
