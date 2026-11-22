package com.mark1.tax.otp;

/**
 * Sends a text message to an E.164 number such as {@code +919876543210}. Indian SMS needs a DLT-registered sender and
 * template, so plug in a provider (MSG91, 2Factor, Twilio, ...) by adding a {@code @Primary} bean that implements
 * this interface; it then replaces {@link UnconfiguredSmsSender}.
 */
public interface SmsSender {

    boolean available();

    void send(String e164, String message);
}
