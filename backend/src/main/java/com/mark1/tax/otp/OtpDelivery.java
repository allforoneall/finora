package com.mark1.tax.otp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;

/**
 * Sends in the background: an SMTP or SMS round trip would otherwise make "account exists" responses measurably
 * slower than "no such account" ones.
 */
@Component
public class OtpDelivery {

    private static final Logger log = LoggerFactory.getLogger(OtpDelivery.class);

    private final EmailSender email;
    private final SmsSender sms;
    private final Executor executor;

    public OtpDelivery(EmailSender email, SmsSender sms, @Qualifier("applicationTaskExecutor") Executor executor) {
        this.email = email;
        this.sms = sms;
        this.executor = executor;
    }

    public boolean available(OtpChannel channel) {
        return channel == OtpChannel.EMAIL ? email.available() : sms.available();
    }

    void send(OtpChannel channel, String destination, OtpPurpose purpose, String code, long validMinutes) {
        executor.execute(() -> {
            try {
                if (channel == OtpChannel.EMAIL) {
                    email.send(destination, subject(purpose), emailBody(purpose, code, validMinutes));
                } else {
                    sms.send(destination, code + " is your Finora " + action(purpose) + " code. It expires in "
                            + validMinutes + " minutes. Do not share it with anyone.");
                }
            } catch (RuntimeException exception) {
                log.error("Could not send a {} code by {}.", purpose, channel, exception);
            }
        });
    }

    private static String subject(OtpPurpose purpose) {
        return purpose == OtpPurpose.PASSWORD_RESET ? "Your Finora password reset code" : "Your Finora verification code";
    }

    private static String action(OtpPurpose purpose) {
        return purpose == OtpPurpose.PASSWORD_RESET ? "password reset" : "verification";
    }

    private static String emailBody(OtpPurpose purpose, String code, long validMinutes) {
        String reason = purpose == OtpPurpose.PASSWORD_RESET
                ? "Someone asked to reset the password of your Finora account."
                : "Use this code to verify your email address in Finora.";
        return reason + "\n\n"
                + "Your code is: " + code + "\n\n"
                + "It expires in " + validMinutes + " minutes. Finora will never ask you for this code by phone or chat.\n"
                + "If you did not ask for it, ignore this email; your password stays the same.\n";
    }
}
