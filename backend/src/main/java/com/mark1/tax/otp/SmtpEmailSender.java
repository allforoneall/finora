package com.mark1.tax.otp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends through the SMTP server in {@code spring.mail.*}. With no server and {@code mark1.otp.log-codes=true}
 * (local development only) the message is written to the log instead.
 */
@Component
public class SmtpEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mail;
    private final String from;
    private final boolean logCodes;

    public SmtpEmailSender(ObjectProvider<JavaMailSender> mail,
                           @Value("${spring.mail.host:}") String host,
                           @Value("${mark1.mail.from:}") String from,
                           @Value("${mark1.otp.log-codes:false}") boolean logCodes) {
        this.mail = host.isBlank() ? null : mail.getIfAvailable();
        this.from = from;
        this.logCodes = logCodes;
        if (this.mail == null) {
            log.warn("No SMTP server is configured (SPRING_MAIL_HOST), so verification and password reset emails cannot be sent.");
        }
    }

    @Override
    public boolean available() {
        return mail != null || logCodes;
    }

    @Override
    public void send(String to, String subject, String body) {
        if (mail == null) {
            if (logCodes) {
                log.warn("DEV ONLY, email not sent. To {}: {} | {}", to, subject, body);
            }
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mail.send(message);
    }
}
