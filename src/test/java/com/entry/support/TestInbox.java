package com.entry.support;

import com.entry.mail.MailGateway;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Records emails instead of sending them (registered as the primary MailGateway in tests). */
public final class TestInbox implements MailGateway {

    public record Email(String to, String subject, String text) {
    }

    private static final List<Email> EMAILS = new CopyOnWriteArrayList<>();
    private static final Pattern TOKEN = Pattern.compile("[?&]token=([A-Za-z0-9_-]+)");

    @Override
    public void send(String to, String subject, String text) {
        EMAILS.add(new Email(to, subject, text));
    }

    /** Emails go out asynchronously after commit, so wait for the {@code count}-th one to {@code to}. */
    public static List<Email> awaitEmails(String to, int count) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(deadline)) {
            List<Email> mine = emailsTo(to);
            if (mine.size() >= count) {
                return mine;
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new AssertionError("Expected " + count + " email(s) to " + to + ", got " + emailsTo(to).size());
    }

    public static List<Email> emailsTo(String to) {
        return EMAILS.stream().filter(e -> e.to().equalsIgnoreCase(to)).toList();
    }

    /** Token from the link in the newest email to {@code to} (after waiting for {@code count} emails). */
    public static String awaitToken(String to, int count) {
        List<Email> mine = awaitEmails(to, count);
        Matcher m = TOKEN.matcher(mine.getLast().text());
        if (!m.find()) {
            throw new AssertionError("No token link in email: " + mine.getLast().text());
        }
        return m.group(1);
    }
}
