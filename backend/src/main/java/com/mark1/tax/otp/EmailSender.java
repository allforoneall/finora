package com.mark1.tax.otp;

public interface EmailSender {

    boolean available();

    void send(String to, String subject, String body);
}
