package com.entry.mail;

/** Sends a plain-text email. SMTP when configured, otherwise the log (see {@link MailConfig}). */
public interface MailGateway {

    void send(String to, String subject, String text);
}
