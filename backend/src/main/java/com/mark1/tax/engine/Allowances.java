package com.mark1.tax.engine;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

/**
 * Salary allowances and perquisites as received in the year, each already part of gross salary. Amounts are yearly;
 * the exempt part is worked out by {@link AllowanceCalculator}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Allowances(
        BigDecimal childrenEducation,
        Integer educationChildren,
        BigDecimal hostel,
        Integer hostelChildren,
        Spent uniform,
        Spent helper,
        Spent academic,
        Spent tourAndTransfer,
        Spent dailyOnTour,
        Spent conveyance,
        Spent leaveTravel,
        /** Transport allowance of an employee who is blind, deaf and dumb, or orthopaedically disabled. */
        BigDecimal disabledTransport,
        /** Running staff of a transport system who get no daily allowance. */
        BigDecimal transportSystem,
        List<AreaAllowance> area,
        BigDecimal mealVouchers,
        /** Meals covered by the vouchers in the year, working days only. */
        Integer meals,
        BigDecimal employerGifts
) {

    public Allowances {
        childrenEducation = Money.nz(childrenEducation);
        hostel = Money.nz(hostel);
        uniform = Spent.of(uniform);
        helper = Spent.of(helper);
        academic = Spent.of(academic);
        tourAndTransfer = Spent.of(tourAndTransfer);
        dailyOnTour = Spent.of(dailyOnTour);
        conveyance = Spent.of(conveyance);
        leaveTravel = Spent.of(leaveTravel);
        disabledTransport = Money.nz(disabledTransport);
        transportSystem = Money.nz(transportSystem);
        area = area == null ? List.of() : area.stream().filter(a -> a != null && a.kind() != null).toList();
        mealVouchers = Money.nz(mealVouchers);
        employerGifts = Money.nz(employerGifts);
    }

    public static Allowances none() {
        return new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);
    }

    @JsonIgnore
    public boolean isEmpty() {
        return childrenEducation.signum() == 0 && hostel.signum() == 0 && uniform.empty() && helper.empty()
                && academic.empty() && tourAndTransfer.empty() && dailyOnTour.empty() && conveyance.empty()
                && leaveTravel.empty() && disabledTransport.signum() == 0 && transportSystem.signum() == 0
                && area.isEmpty() && mealVouchers.signum() == 0 && employerGifts.signum() == 0;
    }

    /** An allowance exempt up to what was actually spent on its purpose. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Spent(BigDecimal received, BigDecimal spent) {

        public Spent {
            received = Money.nz(received);
            spent = Money.nz(spent);
        }

        static Spent of(Spent value) {
            return value == null ? new Spent(null, null) : value;
        }

        @JsonIgnore
        public boolean empty() {
            return received.signum() == 0;
        }

        public BigDecimal exempt() {
            return Money.min(received, spent);
        }
    }

    /** An armed-forces or remote-area allowance with a fixed monthly limit or a share of basic pay. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AreaAllowance(AreaKind kind, BigDecimal amount, Integer months) {

        public AreaAllowance {
            amount = Money.nz(amount);
            if (months == null || months < 1 || months > 12) {
                months = 12;
            }
        }
    }

    public enum AreaKind {
        SIACHEN("Siachen allowance"),
        HIGH_ALTITUDE_MID("High-altitude allowance, 9,000 to 15,000 ft"),
        HIGH_ALTITUDE_TOP("High-altitude allowance, above 15,000 ft"),
        HIGH_ALTITUDE_HIMALAYAN("High-altitude allowance, J&K, Ladakh, Sikkim or Uttarakhand"),
        HIGHLY_ACTIVE_FIELD_AREA("Special compensatory highly active field area allowance"),
        COUNTER_INSURGENCY("Counter-insurgency allowance"),
        FIELD_AREA("Compensatory field area allowance"),
        MODIFIED_FIELD_AREA("Compensatory modified field area allowance"),
        ISLAND_CAPITAL("Island duty allowance, Port Blair, Kavaratti or Agatti"),
        ISLAND_DIFFICULT("Island duty allowance, difficult areas"),
        ISLAND_MORE_DIFFICULT("Island duty allowance, more difficult areas"),
        REMOTE_LOCALITY_1("Remote locality allowance, tough location I"),
        REMOTE_LOCALITY_2("Remote locality allowance, tough location II"),
        REMOTE_LOCALITY_3("Remote locality allowance, tough location III"),
        TRIBAL_AREA("Tribal area or bad-climate allowance"),
        UNDERGROUND("Underground mines allowance");

        private final String label;

        AreaKind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public boolean remoteLocality() {
            return this == REMOTE_LOCALITY_1 || this == REMOTE_LOCALITY_2 || this == REMOTE_LOCALITY_3;
        }

        /** Remote-locality allowances can't be claimed alongside these. */
        public boolean excludesRemoteLocality() {
            return this == FIELD_AREA || this == MODIFIED_FIELD_AREA || this == COUNTER_INSURGENCY;
        }
    }
}
