/**
 * Form 16 and Form 130 PDF parsing. Each PDF is classified as a {@link com.mark1.tax.form16.Form16Case}: the TRACES
 * and AFCAO layouts have their own readers, any other layout is read by its printed labels, and layouts learned from
 * those uploads (package {@code com.mark1.tax.formats}) are read with the captions they print.
 */
package com.mark1.tax.form16;
