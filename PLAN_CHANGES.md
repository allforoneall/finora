# Plan changes

`PROJECT_PLAN.md` stays the scope. This file records decisions that differ from it. Add a dated section whenever the plan changes.

## 24 October 2026

1. The API listens on port **8080**. The plan said 8085. When the Android app is added, the emulator address is `http://10.0.2.2:8080`.

2. v1 calculates **FY 2024-25** as well as FY 2025-26 and Tax Year 2026-27. The sample Form 16 is for Assessment Year 2025-26, so the income was earned in FY 2024-25. That year's new-regime slabs are the Finance Act 2024 slabs: nil up to ₹3,00,000, then 5%, 10%, 15%, 20% and 30%, with the rebate available up to ₹7,00,000. FY 2025-26 keeps the slabs already written in the plan.

3. `POST /api/v1/form16/parse` returns the extracted fields, warnings, and a `suggestedProfile`. That profile is the body for `POST /api/v1/tax/calculate` and `POST /api/v1/tax/recommendations`.

4. Taxable income is rounded to the nearest ₹10, and the final tax to the nearest ₹10. The sample Form 16 prints tax payable of ₹36,572. The engine's rounded liability for the same income is ₹36,570. The ₹2 gap is the employer's figure before that rounding. `differenceFromForm` reports it.

5. This Form 16 includes salary from a previous employer and only the current employer's TDS. The balance computed from this certificate is incomplete until the other employer's TDS is added. The parse response says so.

6. The real Form 16 PDF matches `.gitignore` (`F16_*.pdf`) and is not part of the source tree. The PDF password is not stored in the project. Tests use an anonymized text layout. The local file is checked only when `MARK1_FORM16` and `MARK1_FORM16_PASSWORD` are set.

7. Form 130 is still later, as in milestone M6.
