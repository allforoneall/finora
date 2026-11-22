package com.mark1.tax.api;

import com.fasterxml.jackson.annotation.JsonInclude;

/** {@code code} is set only for errors a client reacts to, e.g. {@code PDF_PASSWORD} to ask for the PDF's password. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String message, String code) {

    public static final String PDF_PASSWORD = "PDF_PASSWORD";
    public static final String RATE_LIMITED = "RATE_LIMITED";

    public ApiError(String message) {
        this(message, null);
    }
}
