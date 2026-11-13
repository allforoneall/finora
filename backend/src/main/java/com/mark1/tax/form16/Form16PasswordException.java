package com.mark1.tax.form16;

/** The PDF is encrypted and the given password, if any, does not open it. Also used for invoice PDFs. */
public class Form16PasswordException extends RuntimeException {

    public Form16PasswordException(String triedPassword) {
        super(triedPassword == null || triedPassword.isEmpty()
                ? "This PDF is locked. Enter its password to open it."
                : "That password did not open the PDF.");
    }
}
