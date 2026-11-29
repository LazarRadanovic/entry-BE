package com.entry.mail;

import com.entry.common.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Spring Boot creates a {@link JavaMailSender} only when {@code spring.mail.host} (env SPRING_MAIL_HOST) is set.
 * Without it, emails are written to the log so local development works with no mail server.
 */
@Slf4j
@Configuration
public class MailConfig {

    @Bean
    MailGateway mailGateway(ObjectProvider<JavaMailSender> senderProvider, AppProperties props,
            @Value("${spring.mail.host:}") String host) {
        // an empty SPRING_MAIL_HOST (e.g. passed through by docker compose) still makes Boot create a sender
        JavaMailSender sender = host.isBlank() ? null : senderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("No SPRING_MAIL_HOST configured: account emails are written to the log instead of being sent");
            return (to, subject, text) -> log.info("Email to {} | {}\n{}", to, subject, text);
        }
        String from = props.mail().from();
        return (to, subject, text) -> {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(text);
            sender.send(message);
        };
    }
}
