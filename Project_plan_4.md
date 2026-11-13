# Mark1 – Plan 4: Consent, Form 16 training data, feedback, and tax-saving opportunities

Changes on top of `Project_plan_3.md`.

## Why

We want to improve the Form 16 parser and the suggestions over time, and to tell users which expenses and invoices can lower their tax. Under India's Digital Personal Data Protection Act, 2023, data used to improve the product needs its own consent, must be limited to that purpose, and must be deleted when consent is withdrawn.

## 1. Consent (per user, per purpose)

| Purpose | What it allows | When withdrawn |
|---|---|---|
| `FORM16_TRAINING` | Keep an encrypted copy of each uploaded Form 16 so we can measure and improve the parser | All stored Form 16 copies of the user are deleted immediately |
| `PRODUCT_ANALYTICS` | Record anonymous corrections (value we read vs value the user confirmed) and suggestion events (shown, dismissed, acted on) | Nothing new is recorded. Already recorded rows carry no user id, so they cannot be traced back |

Both are off by default. Policy version `2026-10` is stored with each choice.

- `GET /api/v1/me/consents`
- `PUT /api/v1/me/consents/{purpose}` with `{ "granted": true }`

## 2. Encrypted Form 16 store (training data)

- Each user gets their own random AES-256 data key (`user_data_key`). That key is itself encrypted with the server master key (`MARK1_PII_KEY`), so a database dump alone reveals nothing.
- On upload, when `FORM16_TRAINING` is granted:
  1. the PDF password protection is removed;
  2. the PDF is encrypted with the user's key, bound to the user id;
  3. it is stored in `form16_document` with the parser output and a layout fingerprint.
- One copy is kept per user per year; a new upload replaces the old one.
- Retention is 365 days (`mark1.training.retention`). A daily job deletes expired copies.
- Deleting the account deletes the key and documents (cascade). Without the key, any copy left in a backup cannot be read.
- Users can list and delete their copies at any time: `GET`/`DELETE /api/v1/me/form16-documents`.

Admin (admin token, audited):
- `GET /api/v1/admin/training/form16`: list of stored copies (metadata only).
- `GET /api/v1/admin/training/form16/{id}/pdf`: decrypted PDF, for layout work.
- `GET /api/v1/admin/training/form16/evaluation`: re-runs the current parser on every stored copy and compares each field with the profile the user confirmed. It gives accuracy per field and lists the layouts that fail. This is the training and evaluation loop: change the parser, run the evaluation, and compare.

The parser stays rule-based. A machine-learning model only makes sense once there are enough stored and confirmed documents, and this store is what makes that possible later.

## 3. Correction feedback (anonymous, needs `PRODUCT_ANALYTICS`)

Table `extraction_feedback` has no user id. Each row holds source, field, value read, value confirmed, whether it was corrected, layout fingerprint, and year.

- **Form 16**: after an upload, the first manual save of the profile is compared field by field with what the parser read.
- **Invoices**: when an invoice is created from a draft, the client sends the draft values in `extracted`. Category, amount, GST and date are compared.
- Only numbers, dates and categories are recorded. Names, PAN, GSTIN and addresses are never recorded.

## 4. Recommendation events (anonymous, needs `PRODUCT_ANALYTICS`)

`POST /api/v1/me/years/{year}/recommendations/events` with `{recommendationId, action: SHOWN | DISMISSED | ACTED}`. Each row stores only an income band, age group and regime. The admin view `GET /api/v1/admin/analytics/recommendations` shows the counts, used to rank suggestions later.

## 5. Opportunities: what the user is missing

`GET /api/v1/me/years/{year}/opportunities` uses the saved profile plus the user's invoices. Each item gives:
- the section and the unused limit;
- the tax saved under the old regime;
- the change in the user's best tax (the honest number);
- whether it makes the old regime cheaper;
- the documents to upload;
- the invoice category to pre-fill.

Items:
- 80C room
- extra NPS under 80CCD(1B)
- 80D for self and for parents, and the preventive check-up
- HRA when rent is not declared (shows the rent that gives the full exemption)
- home-loan interest under 24(b), if applicable
- 80E education-loan interest
- employer NPS under 80CCD(2) (both regimes)
- employer meal vouchers (both regimes from tax year 2026-27)

If the new regime stays cheaper even after all of these, the report says so: "do not buy products for tax".

## 6. Official benefits catalog (buying, selling, spending, food)

`backend/src/main/resources/tax-benefits.yaml`, served at `GET /api/v1/tax/benefits?year=&type=` (public) and attached to the opportunities report. Each entry has its type, the regime it applies to, the years, conditions and the official source URL. Sources: incometax.gov.in (Salaried Individuals for AY 2026-27), incometaxindia.gov.in (Deductions, Exemptions from Capital Gains, Section 112A), and Income-tax Rules 2026, Rule 15.

| Type | Benefit |
|---|---|
| BUY | Home loan: 24(b) interest up to ₹2L (self-occupied); principal, stamp duty and registration under 80C |
| BUY | EV loan 80EEB up to ₹1.5L, only for loans sanctioned 1 Apr 2019 – 31 Mar 2023 |
| BUY | Health insurance and preventive check-up (80D) |
| SPEND | Specified-disease treatment 80DDB (₹40k; ₹1L senior); disabled dependent 80DD (₹75k / ₹1.25L); own disability 80U |
| SPEND | Rent without HRA: 80GG (lowest of ₹5,000/month, 25% of income, rent minus 10% of income; Form 10BA) |
| SPEND | Donations 80G; political parties 80GGC (no cash) |
| SPEND | Children's tuition fees (80C) |
| FOOD | Employer meal vouchers: ₹200 per meal, both regimes, from 1 Apr 2026 (₹50 and old regime only before). Restaurant and grocery bills give no benefit, and GST on food cannot be claimed |
| GIFT | Employer gifts and vouchers below ₹15,000 a year are tax-free (from 1 Apr 2026) |
| SELL | Listed shares and equity funds held over 12 months: first ₹1.25L of gains a year is exempt (112A) |
| SELL | House: reinvest in a house under section 54 (cap ₹10 crore), or 54EC bonds up to ₹50L within 6 months |
| SELL | Other long-term assets (gold, land, shares): 54F, reinvest the sale amount in one house |
| SAVE | Savings interest 80TTA ₹10k; seniors 80TTB ₹50k |
| SALARY | Employer NPS 80CCD(2), 14% in the new regime. HRA at 50% also for Bengaluru, Hyderabad, Pune and Ahmedabad from TY 2026-27. Children's education allowance ₹3,000/month and hostel allowance ₹9,000/month per child (up to 2) from 1 Apr 2026 |
| NONE | Ordinary purchases (phones, clothes, groceries, travel): no income-tax benefit, and individuals cannot claim GST |

Section numbers follow the Income-tax Act, 1961. From tax year 2026-27 the Income-tax Act, 2025 renumbers them; the engine's `sectionLabels` handle that for the deductions it calculates.

## New tables (migration V3)

`user_data_key`, `consent`, `form16_document`, `extraction_feedback`, `recommendation_event`, plus `tax_profile.extracted_json` and `tax_profile.layout` (parser output kept until the first manual save, for feedback).

## Not in scope / later

- Choosing an ML model, which needs a few hundred confirmed documents first.
- Product-level advice (named funds or policies), which needs registration as a SEBI investment adviser.
- Engine support for 80GG, 80DDB, 80DD, 80U and capital gains. These are informational for now.
