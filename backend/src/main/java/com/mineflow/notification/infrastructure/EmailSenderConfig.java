package com.mineflow.notification.infrastructure;

import com.mineflow.common.config.MineflowProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Email delivery. Default mode "log" only logs (development and tests); "smtp" sends through the
 * configured SMTP server (spring.mail.*).
 */
@Configuration
public class EmailSenderConfig {

    private static final Logger log = LoggerFactory.getLogger(EmailSenderConfig.class);

    @Bean
    @ConditionalOnProperty(prefix = "mineflow.notifications", name = "email-mode", havingValue = "smtp")
    EmailSender smtpEmailSender(JavaMailSender mailSender, MineflowProperties properties) {
        return (recipients, subject, body) -> {
            if (recipients.isEmpty()) {
                return;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.notifications().fromAddress());
            message.setBcc(recipients.toArray(String[]::new));
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        };
    }

    @Bean
    @ConditionalOnProperty(prefix = "mineflow.notifications", name = "email-mode", havingValue = "log",
            matchIfMissing = true)
    EmailSender loggingEmailSender() {
        return (recipients, subject, body) ->
                log.info("[email:log-mode] to {} recipient(s): {}", recipients.size(), subject);
    }
}
