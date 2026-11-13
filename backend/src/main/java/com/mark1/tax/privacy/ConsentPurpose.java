package com.mark1.tax.privacy;

public enum ConsentPurpose {
    FORM16_TRAINING("Keep an encrypted copy of my Form 16 for up to a year to improve how Finora reads Form 16s. Withdrawing deletes the copies."),
    PRODUCT_ANALYTICS("Record anonymous corrections and which suggestions I use, without my name, PAN, or user id, to improve suggestions.");

    private final String description;

    ConsentPurpose(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
