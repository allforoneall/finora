# Mark1 — Form 16 Tax Calculator & Savings Advisor

Mark1 helps salaried people in India understand **how much income tax they owe** and **how they can legally pay less**.
The user uploads their **Form 16** (PDF issued by their employer). Mark1 reads it, calculates tax under the
**Old** and **New** tax regimes, and then recommends specific purchases and investments (insurance, ELSS, PPF, NPS,
home-loan interest, rent, and others) that would reduce their tax, with the exact amount saved for each one.

- **Backend:** Spring Boot (Java 21, Maven)
- **Client:** Android app (Kotlin, Jetpack Compose)
- **Status:** Planning. This document is the source of truth for scope and tax rules before code is written.

> Disclaimer shown in-app: Mark1 gives estimates for guidance only. It is not tax or legal advice. Users should confirm
> with a Chartered Accountant or the Income Tax e-filing portal before filing.

---

## 1. Problem & Goals

Most salaried taxpayers receive a Form 16 once a year and do not know:

1. Whether the tax deducted (TDS) matches what they actually owe, or whether they will get a refund or owe more.
2. Which regime (Old or New) is cheaper for them.
3. What they could still buy or invest in to reduce their tax, and how much each option is actually worth.

### Goals (v1)

| # | Goal |
|---|------|
| G1 | Upload a Form 16 PDF from the phone and extract salary, exemptions, deductions and TDS automatically. |
| G2 | Let the user review and correct every extracted value (PDF layouts differ between employers). |
| G3 | Calculate tax under the regime the user selects, and show the other regime side by side. |
| G4 | Show the refund or balance payable: `tax liability - TDS already deducted`. |
| G5 | Recommend savings actions ranked by rupees saved, with the remaining headroom in each deduction limit. |
| G6 | Let the user run "what if" scenarios (e.g. "If I put ₹50,000 in NPS, how much do I save?"). |

### Non-goals (v1)

- Filing the ITR on the user's behalf.
- Business or professional income, capital gains computation, foreign income, or HUF / company taxpayers.
- Storing PDFs long-term (we parse and discard, see §8).

---

## 2. Tax Law Reference (researched October 2026)

### 2.1 Which law applies? Important for this project

India replaced the **Income-tax Act, 1961** with the **Income-tax Act, 2025** with effect from **1 April 2026**.

| Income earned in | Governing law | Year terminology | Salary TDS certificate |
|---|---|---|---|
| FY 2025-26 (Apr 2025 – Mar 2026) | Income-tax Act, 1961 | AY 2026-27 | **Form 16** (issued by 15 June 2026) |
| FY 2026-27 (Apr 2026 – Mar 2027) | Income-tax Act, 2025 | **Tax Year 2026-27** (no more "AY") | **Form 130** (first issue due by 15 June 2027) |

Consequences for Mark1:

- Every Form 16 a user can hold today (Oct 2026) is for FY 2025-26 or earlier, and is under the **1961 Act**.
- For the current year's planning (Tax Year 2026-27), recommendations must use the **2025 Act** section numbers.
- The parser must support **Form 16** now and **Form 130** (Parts A, B and C) from mid-2027.
- **Slabs, rates, rebate amounts and deduction limits did not change** between FY 2025-26 and Tax Year 2026-27
  (Budget 2026 made no slab changes). Only the section numbers changed. So one rule set covers both, with a
  section-label map per year.

### 2.2 Section mapping (old → new) used in the UI

| What it is | 1961 Act | 2025 Act |
|---|---|---|
| New tax regime (default) | 115BAC | 202 |
| Standard deduction on salary | 16(ia) | 19 |
| Home-loan interest (house property) | 24(b) | 22 |
| Life insurance, PPF, ELSS, EPF, etc. | 80C | 123 (items in Schedule XV) |
| NPS (employee, additional, employer) | 80CCD(1), 80CCD(1B), 80CCD(2) | 124 |
| Health insurance | 80D | 126 |
| Education-loan interest | 80E | 129 |
| Rebate for lower incomes | 87A | 156 |
| TDS on salary | 192 | 392 |
| Salary TDS certificate | Form 16 | Form 130 (under section 395) |

> Section numbers above were checked against the text of the Income-tax Act, 2025 (as amended by Finance Act 2026)
> and secondary sources. They will be kept in a config file (`tax-rules/*.yaml`) so corrections do not require code changes.

### 2.3 New Tax Regime — slabs (FY 2025-26 and Tax Year 2026-27)

Same for every age group.

| Taxable income | Rate |
|---|---|
| Up to ₹4,00,000 | Nil |
| ₹4,00,001 – ₹8,00,000 | 5% |
| ₹8,00,001 – ₹12,00,000 | 10% |
| ₹12,00,001 – ₹16,00,000 | 15% |
| ₹16,00,001 – ₹20,00,000 | 20% |
| ₹20,00,001 – ₹24,00,000 | 25% |
| Above ₹24,00,000 | 30% |

- **Standard deduction:** ₹75,000 (or salary, if lower).
- **Rebate (87A / s.156):** up to ₹60,000 for residents with taxable income ≤ ₹12,00,000, so tax is nil up to ₹12 lakh
  (₹12.75 lakh gross salary after standard deduction).
- **Marginal relief:** just above ₹12 lakh, tax cannot exceed the income above ₹12 lakh (applies up to ≈ ₹12,70,588).
- **Rebate does not apply** to tax on special-rate income such as short-term capital gains on listed equity.
- **Allowed deductions:** employer NPS contribution (up to 14% of basic + DA), family pension deduction (₹25,000),
  interest on a **let-out** property. Not allowed: HRA, LTA, 80C, 80D, 80E, self-occupied home-loan interest, etc.

### 2.4 Old Tax Regime — slabs (unchanged)

| Taxable income | Below 60 | 60 – 79 (resident) | 80+ (resident) |
|---|---|---|---|
| Up to ₹2,50,000 | Nil | Nil | Nil |
| ₹2,50,001 – ₹3,00,000 | 5% | Nil | Nil |
| ₹3,00,001 – ₹5,00,000 | 5% | 5% | Nil |
| ₹5,00,001 – ₹10,00,000 | 20% | 20% | 20% |
| Above ₹10,00,000 | 30% | 30% | 30% |

- **Standard deduction:** ₹50,000.
- **Rebate (87A / s.156):** up to ₹12,500 for residents with taxable income ≤ ₹5,00,000.
- Must be actively chosen (default is the New regime). Salaried users can switch every year while filing.

### 2.5 Surcharge and cess (both regimes)

| Total income | Surcharge (New) | Surcharge (Old) |
|---|---|---|
| Up to ₹50 lakh | Nil | Nil |
| ₹50 lakh – ₹1 crore | 10% | 10% |
| ₹1 crore – ₹2 crore | 15% | 15% |
| ₹2 crore – ₹5 crore | 25% | 25% |
| Above ₹5 crore | 25% (capped) | 37% |

- Marginal relief applies at each surcharge threshold.
- **Health & Education Cess:** 4% on (tax + surcharge).

### 2.6 Deductions & exemptions that drive savings recommendations (Old regime unless marked)

| Item | Old section → New section | Limit | Examples the app suggests |
|---|---|---|---|
| Investments / payments | 80C → 123 | ₹1,50,000 combined | ELSS mutual funds, PPF, EPF (employee share), life insurance premium, 5-yr tax-saver FD, NSC, Sukanya Samriddhi, children's tuition fees, home-loan principal, stamp duty on a new house |
| Additional NPS (self) | 80CCD(1B) → 124 | ₹50,000 over and above 80C | NPS Tier-I contribution |
| Employer NPS (**both regimes**) | 80CCD(2) → 124 | 14% of basic+DA (New), 10% (Old, private sector); EPF+NPS+superannuation employer total ≤ ₹7.5 lakh | Ask HR to restructure CTC |
| Health insurance | 80D → 126 | ₹25,000 self/family (₹50,000 if senior) + ₹25,000 parents (₹50,000 if senior). Max ₹1,00,000. Includes ₹5,000 preventive check-up | Buy a family floater / parents' policy |
| Education-loan interest | 80E → 129 | No cap, 8 years | — |
| Home-loan interest (self-occupied) | 24(b) → 22 | ₹2,00,000 | — |
| HRA exemption | 10(13A) | Least of: HRA received; rent − 10% of salary; 50% of salary (metro) / 40% (non-metro) | Pay rent with receipts / landlord PAN if rent > ₹1 lakh/yr |
| Rent without HRA | 80GG | Least of ₹5,000/month, 25% of total income, rent − 10% of income | Self-employed or no HRA in CTC |
| Savings-account interest | 80TTA / 80TTB | ₹10,000 (₹50,000 for seniors, incl. FD interest) | — |
| Donations | 80G | 50% or 100% of donation, some capped at 10% of income | PM CARES, approved charities |
| Disability (self / dependant) | 80U / 80DD | ₹75,000 / ₹1,25,000 (severe) | — |
| Leave Travel Allowance | 10(5) | Actual travel fare, 2 journeys in a 4-year block | Keep tickets |

Sources used:
- Income-tax Act, 2025 (as amended by Finance Act, 2026) — incometaxindia.gov.in
- FAQs on Interplay and Transition (1961 → 2025 Act) — incometaxindia.gov.in
- Memorandum to Finance Bill, 2026 (no change in rates) — indiabudget.gov.in
- FAQs on New vs Old Regime — incometax.gov.in
- Secondary summaries: Zoho Payroll, Taxmann, ClearTax, Economic Times, Mint (Feb 2026)

---

## 3. How the app works (user flow)

```
Android app                               Spring Boot backend
-----------                               -------------------
1. Onboarding: age group, residency,
   metro city?, Financial Year
2. Pick Form 16 PDF (+ password if any) ─► POST /api/v1/form16/parse
                                          PDFBox text extraction → field parser
3. Review screen: edit extracted values ◄─ ExtractedForm16 (with confidence per field)
4. Select regime (Old / New)            ─► POST /api/v1/tax/calculate
5. Result: tax, TDS, refund / payable,  ◄─ TaxResult for BOTH regimes + recommended regime
   slab-by-slab breakdown
6. "Save more" tab                      ─► POST /api/v1/tax/recommendations
   ranked suggestions + headroom        ◄─ List<Recommendation>
7. What-if: slider for each suggestion  ─► POST /api/v1/tax/calculate (with extra deductions)
```

Form 16 PDFs are often password-protected. The usual password is **PAN in lowercase + date of birth (DDMMYYYY)**,
so the app will offer to build the password from the user's PAN and DOB.

---

## 4. Data extracted from Form 16

**Part A** (TDS certificate, from TRACES): employer name and TAN, employee name and PAN, assessment year,
quarter-wise TDS deducted and deposited.

**Part B** (salary computation, from employer):

| Field | Used for |
|---|---|
| Gross salary: 17(1) salary, 17(2) perquisites, 17(3) profits in lieu | Gross income |
| Exempt allowances under section 10: HRA, LTA, others | Old-regime taxable salary |
| Standard deduction, professional tax, entertainment allowance | Net salary |
| Income from house property (loss from home-loan interest) | Other income / set-off |
| Income from other sources reported to employer | Gross total income |
| Chapter VI-A deductions: 80C, 80CCC, 80CCD(1), 80CCD(1B), 80CCD(2), 80D, 80E, 80G, 80TTA, others | Old-regime deductions |
| Regime opted (115BAC: Yes/No) | Default regime selection |
| Total taxable income, tax, rebate, surcharge, cess, relief u/s 89 | Cross-check with our calculation |
| Net tax payable / TDS | Refund or balance due |

Parsing strategy:
1. Extract text with **Apache PDFBox** (keeps line order on TRACES-generated PDFs).
2. Match labels with tolerant regexes (e.g. `Gross\s+Salary`, `Section\s+80C`) and read the amount on the same
   or next line.
3. Each field gets a confidence score; low-confidence fields are highlighted on the review screen.
4. Fallback: if extraction fails (scanned image PDF), the user enters values manually. OCR is a later milestone.

---

## 5. Calculation engine (backend)

Pure Java, no I/O, fully unit tested. Rules loaded from `tax-rules/fy2025-26.yaml` and `tax-rules/ty2026-27.yaml`.

```
grossSalary
 − exemptions (HRA, LTA, ...)            [Old only]
 − standardDeduction (50k Old / 75k New)
 − professionalTax                        [Old only]
 + houseProperty (loss capped at ₹2 lakh set-off)
 + otherIncome
 = grossTotalIncome
 − chapterVIA deductions (capped per section) [Old: all; New: only employer NPS etc.]
 = taxableIncome (rounded to nearest ₹10)
 → slabTax
 − rebate (87A / s.156) and marginal relief
 + surcharge (with marginal relief)
 + cess 4%
 = totalTaxLiability (rounded to nearest ₹10)
 − TDS already deducted
 = refund (negative) or balance payable (positive)
```

The engine always calculates **both regimes** and returns the cheaper one as `recommendedRegime`, even if the
user selected the other one.

### Recommendation engine

For each rule in §2.6 that applies to the user's situation:

1. `headroom = limit − alreadyClaimed` (e.g. 80C limit ₹1,50,000 − ₹90,000 claimed = ₹60,000).
2. Re-run the engine with the headroom filled → `taxSaved = currentTax − newTax`.
3. Also compute whether filling it would make the Old regime beat the New regime ("break-even deductions").
4. Rank by `taxSaved`, attach plain-language advice, examples (ELSS, PPF, ...), lock-in period and risk level.

Example output: *"You have ₹60,000 left under Section 80C. Investing it in ELSS or PPF saves ₹18,720 under the Old
regime. Even after this, the New regime is still ₹4,100 cheaper for you."*

---

## 6. Architecture

### 6.1 Backend — `mark1/backend`

| Concern | Choice |
|---|---|
| Language / runtime | Java 21 (LTS) |
| Framework | Spring Boot 3.x, Spring Web, Validation, Actuator |
| Build | Maven (wrapper `./mvnw` committed) |
| PDF | Apache PDFBox 3.x |
| Money | `BigDecimal`, always rounded per Income Tax rules |
| API docs | springdoc-openapi (Swagger UI at `/swagger-ui.html`) |
| Tests | JUnit 5, AssertJ, sample Form 16 fixtures (anonymised) |
| Storage | None in v1 (stateless). PostgreSQL later if we add accounts/history. |

Package layout:

```
com.mark1.tax
├── api            // REST controllers, DTOs, error handling
├── form16         // PDF parsing: Form16Parser, Form130Parser, field extractors
├── engine         // TaxCalculator, SlabCalculator, Rebate, Surcharge, Cess
├── rules          // YAML-backed TaxRules per financial / tax year
└── advisor        // RecommendationEngine, savings rules
```

### 6.2 REST API (v1)

| Method & path | Body | Returns |
|---|---|---|
| `POST /api/v1/form16/parse` | multipart: `file`, optional `password` | `ExtractedForm16` (fields + confidence) |
| `POST /api/v1/tax/calculate` | `TaxProfile` (income, deductions, age, regime, year) | `TaxComparison` (Old + New + recommended) |
| `POST /api/v1/tax/recommendations` | `TaxProfile` | `List<Recommendation>` |
| `GET /api/v1/tax/rules/{year}` | — | slabs and limits (for the app's info screens) |
| `GET /actuator/health` | — | health check |

### 6.3 Android app — `mark1/android`

| Concern | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM, single-activity, Navigation Compose |
| Networking | Retrofit + OkHttp + kotlinx.serialization |
| DI | Hilt |
| File picking | Storage Access Framework (`ACTION_OPEN_DOCUMENT`, `application/pdf`) |
| Min / target SDK | 26 / 35 |
| Build | Gradle (Kotlin DSL) |

Screens: Onboarding → Upload Form 16 → Review values → Regime picker → Tax summary → Save more (recommendations)
→ What-if simulator → About / disclaimer.

During development the app calls the backend at `http://10.0.2.2:8085` (emulator → host machine).

---

## 7. Repository layout

```
mark1/
├── PROJECT_PLAN.md        // this file
├── README.md              // how to run (added with the first code)
├── backend/               // Spring Boot + Maven
│   ├── pom.xml
│   └── src/main/resources/tax-rules/
└── android/               // Android Studio project (Gradle)
```

---

## 8. Privacy & security

Form 16 contains PAN, salary and employer details, which is sensitive personal data.

- PDFs are processed in memory and **never written to disk or logged**.
- PAN is masked in all responses except the review screen (`ABCDE****F`).
- HTTPS only outside local development; the Android app disallows cleartext traffic in release builds.
- No account or storage in v1. If added later: encryption at rest, user-initiated delete, consent screen (DPDP Act, 2023).

---

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| M0 | This plan + toolchain installed (JDK 21, Maven, Android SDK) | Plan approved |
| M1 | Backend skeleton + tax engine for FY 2025-26 and Tax Year 2026-27 | Unit tests pass for both regimes, rebate, marginal relief, surcharge |
| M2 | Form 16 PDF parser | Extracts all §4 fields from 3+ sample PDFs (TRACES format) |
| M3 | Recommendation engine + what-if | Ranked suggestions with correct rupee savings |
| M4 | Android app: upload → review → result | End-to-end on emulator against local backend |
| M5 | Android: Save more + what-if screens, polish, error states | Usable demo |
| M6 | Form 130 support (Tax Year 2026-27 certificates), OCR for scanned PDFs | Parses Form 130 samples |

---

## 10. Software needed on the development machine

| Tool | Purpose |
|---|---|
| JDK 21 (Temurin / OpenJDK) | Backend and Android Gradle builds |
| Apache Maven 3.9+ (or the Maven wrapper) | Backend build |
| Android SDK command-line tools, platform 35, build-tools | Android build |
| Gradle (via wrapper) | Android build |
| Android Studio (on the developer's own computer) | Running the app on an emulator or phone |

---

## 11. Open questions

1. Which financial years must v1 support — only FY 2025-26 (Form 16), or also earlier years?
2. Should recommendations include product links (e.g. specific ELSS funds), or stay generic?
3. Is a login / saved history needed, or is a stateless, privacy-first app preferred?
4. Will the backend be hosted (and where), or run locally for now?
5. Should the app also support other income (interest, rent, capital gains) beyond what is in Form 16?
