# Mark1 – Project plan 6: Indian Air Force (AFCAO) Form 16 and FY 2023-24

Follows `Project_plan_5.md`. Until now the parser read only the TRACES Form 16 layout. Defence personnel get Part B from their pay office in a different layout, so their uploads failed with "does not look like a Form 16 with Part B".

## What the AFCAO layout looks like

- Header `INDIAN AIR FORCE`, `TAN : …  FY: 2023-24  AY: 2024-25` on one line, then service number, rank, name and unit, then `DOB … PAN …`.
- Whole-rupee amounts left-padded with asterisks: `**42087`, `*673900`, `******0`. No commas, no paise.
- Regime question: "Opted for Old Tax Regime NO" (NO = new regime).
- Items numbered 1–22: salary (1), section 10 allowances (2(a)–(f)), section 16 (4–5), other income including interest on PF contributions above ₹5 lakh (7(a)–(c)), Chapter VI-A (10) with its own letters (j = 80G, k = 80TTA), tax (13–18), relief under section 89 (19), net tax (20), TDS under section 192(1) (21).
- Note 1 breaks salary into basic pay, dearness allowance, transport allowance, HRA and other allowances.
- In the new regime the 80C row shows only the gross amount; the deductible amount (0) is on the 10(d) total row.

## Changes

- `form16/AfcaoForm16Reader`: line-based reader chosen by `Form16Parser.parseText` when the text has `INDIAN AIR FORCE`, `AFCAO`, or both "Opted for Old Tax Regime" and "Total Salary Received from current Employer". It reuses the parser's consistency checks and confidence marking. Ten checks: salary received, section 16, salary income, other income, gross total income, Chapter VI-A, taxable income, tax payable, net tax after section 89 relief, Note 1 total, and quarterly TDS against section 192(1) TDS.
- Profile suggestions specific to this layout:
  - `basicPlusDa` = basic pay + dearness allowance (used for HRA and employer NPS what-ifs);
  - age group from the date of birth (senior if 60 or more by 31 March of the year); the date of birth itself is not stored;
  - 80C, 80CCC and 80CCD(1) use the gross amounts, so the old-regime comparison sees the investments even when the new regime gave no deduction (the calculator ignores them in the new regime and caps them at ₹1,50,000 in the old);
  - other income includes taxable PF interest.
- Warnings for section 10 allowances listed but not counted in the exemption total, 80C payments not deducted under the new regime, taxable PF interest, and section 89 relief.
- `tax-rules/fy2023-24.yaml`: new-regime slabs 0/3/6/9/12/15 lakh (5–30%), standard deduction ₹50,000 in both regimes, rebate up to ₹7 lakh (new) and ₹5 lakh (old), employer NPS 10% in both regimes, new-regime surcharge capped at 25%, family pension deduction ₹15,000.
- Benefits catalog: FY 2023-24 gets its own equity long-term gains entry (₹1,00,000 exempt, 10%) and employer NPS entry (10% in both regimes for private employers); the current entries start from FY 2024-25.
- The Android year chip offers FY 2023-24.
- Tests use a made-up certificate in the AFCAO layout (`Form16Samples.AFCAO_LAYOUT`). A real PDF can be checked locally with `MARK1_AFCAO_FORM16` and `MARK1_AFCAO_FORM16_PASSWORD`; real files and passwords are never committed.

## Next steps

- Army (PCDA) and Navy pay-office Form 16 layouts, once sample PDFs are available.
- Central government employers get employer NPS up to 14% in both regimes; the rules use the private-employer 10% for FY 2023-24.
