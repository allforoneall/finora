package com.mark1.tax.invoice;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "invoice")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "tax_year", nullable = false)
    private String taxYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceCategory category;

    private String seller;

    @Column(name = "seller_gstin")
    private String sellerGstin;

    @Column(name = "invoice_number")
    private String invoiceNumber;

    @Column(name = "invoice_date")
    private LocalDate invoiceDate;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "gst_amount")
    private BigDecimal gstAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false)
    private PaymentMode paymentMode;

    @Column(name = "declared_to_employer", nullable = false)
    private boolean declaredToEmployer;

    @Column(name = "donation_percent")
    private Integer donationPercent;

    @Column(name = "donation_capped", nullable = false)
    private boolean donationCapped;

    private String note;

    @Column(name = "loan_sanctioned_on")
    private LocalDate loanSanctionedOn;

    @Column(name = "repair_loan", nullable = false)
    private boolean repairLoan;

    @Column(name = "severe_disability", nullable = false)
    private boolean severeDisability;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Invoice() {
    }

    public Invoice(Long userId, String taxYear, InvoiceRequest request) {
        this.userId = userId;
        this.createdAt = Instant.now();
        update(taxYear, request);
    }

    /** Replaces every field the user enters; the owner and creation time stay. */
    public void update(String taxYear, InvoiceRequest request) {
        this.taxYear = taxYear;
        this.category = request.category();
        this.seller = request.seller();
        this.sellerGstin = request.sellerGstin() == null || request.sellerGstin().isBlank()
                ? null
                : request.sellerGstin().trim().toUpperCase();
        this.invoiceNumber = request.invoiceNumber();
        this.invoiceDate = request.invoiceDate();
        this.amount = request.amount();
        this.gstAmount = request.gstAmount();
        this.paymentMode = request.paymentMode() == null ? PaymentMode.DIGITAL : request.paymentMode();
        this.declaredToEmployer = Boolean.TRUE.equals(request.declaredToEmployer());
        this.donationPercent = request.donationPercent();
        this.donationCapped = Boolean.TRUE.equals(request.donationCapped());
        this.note = request.note();
        this.loanSanctionedOn = request.loanSanctionedOn();
        this.repairLoan = Boolean.TRUE.equals(request.repairLoan());
        this.severeDisability = Boolean.TRUE.equals(request.severeDisability());
    }

    public LocalDate getLoanSanctionedOn() {
        return loanSanctionedOn;
    }

    public boolean isRepairLoan() {
        return repairLoan;
    }

    public boolean isSevereDisability() {
        return severeDisability;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getTaxYear() {
        return taxYear;
    }

    public InvoiceCategory getCategory() {
        return category;
    }

    public String getSeller() {
        return seller;
    }

    public String getSellerGstin() {
        return sellerGstin;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public LocalDate getInvoiceDate() {
        return invoiceDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getGstAmount() {
        return gstAmount;
    }

    public PaymentMode getPaymentMode() {
        return paymentMode;
    }

    public boolean isDeclaredToEmployer() {
        return declaredToEmployer;
    }

    public Integer getDonationPercent() {
        return donationPercent;
    }

    public boolean isDonationCapped() {
        return donationCapped;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
