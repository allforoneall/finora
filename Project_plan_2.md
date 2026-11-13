# Mark1 — Project plan 2: accounts, qualifying invoices, and savings report

This plan extends `PROJECT_PLAN.md` (plan 1) and `PLAN_CHANGES.md`. Where they disagree, this file wins. Tax slabs, rates, and section mapping in plan 1 §2 still apply.

## 1. What changed and why

| Plan 1 | Plan 2 |
|---|---|
| Stateless. No accounts, nothing stored. | Many users with **email and password** accounts. Each user's tax profile and invoices are stored. |
| Savings come only from "what if you invested X". | Users also upload the **invoices and receipts** they already have. Mark1 checks which ones qualify for a deduction and computes the real rupee saving. |
| No business model. | Revenue model is **decided later**. The free estimate stays free. Nothing here locks in a paid feature. |

### 1.1 What GST invoices can and cannot do

The idea behind this plan was "collect every GST invoice, because the government gives an incentive on purchases". For a salaried individual, that is not how Indian tax works:

- **GST paid on personal purchases is not refunded or deducted from income tax.** Only GST-registered businesses can claim GST back as input tax credit. Mark1 v2 does not support businesses.
- A purchase lowers income tax only when the law lists it as a deduction or exemption, such as a health insurance premium, tuition fees, or rent. Most of these apply **only under the old regime**. Under the new regime almost none count, so for many users the saving is zero. Mark1 says so plainly.

So Mark1 collects only **qualifying** invoices and receipts, and never promises a saving the law does not give.

## 2. Qualifying purchases (v2)

Limits are per financial year. "Old only" means the purchase saves nothing under the new regime.

| Category | Section (1961 → 2025 Act) | Rule applied | Regime |
|---|---|---|---|
| Life insurance premium | 80C → 123 | Shares the ₹1,50,000 combined limit | Old only |
| Children's tuition fees | 80C → 123 | Tuition part only, not development or transport fees. Shares the ₹1,50,000 limit. | Old only |
| Other 80C investment (PPF, ELSS, tax-saver FD) | 80C → 123 | Shares the ₹1,50,000 limit | Old only |
| Home-loan principal | 80C → 123 | Shares the ₹1,50,000 limit | Old only |
| Health insurance: self, spouse, children | 80D → 126 | ₹25,000, or ₹50,000 if the taxpayer is a senior. No cash payment. | Old only |
| Health insurance: parents | 80D → 126 | ₹25,000, or ₹50,000 if a parent is a senior. No cash payment. | Old only |
| Preventive health check-up | 80D → 126 | ₹5,000 inside the 80D limits. Cash allowed. | Old only |
| NPS Tier I (own contribution) | 80CCD(1B) → 124 | ₹50,000 above 80C | Old only |
| Education-loan interest | 80E → 129 | No cap | Old only |
| Home-loan interest (self-occupied) | 24(b) → 22 | ₹2,00,000 | Old only |
| Rent receipts | 10(13A) → s.11, Schedule III item 11 | Uses the HRA formula with basic pay from Form 16 | Old only |
| Donations | 80G → 133 | 100% or 50% of the donation. Some funds are capped at 10% of adjusted gross total income. Cash above ₹2,000 not allowed. | Old only |

Not in v2: LTA, 80GG (rent without HRA), 80EEB (EV-loan interest), 80DD/80U (disability), and input tax credit for businesses.

### 2.1 Avoiding double counting

A Form 16 can already include deductions the employee declared to the employer. Each invoice has a `declaredToEmployer` flag. Invoices marked `true` are assumed to be inside the Form 16 figures and are not added again.

## 3. User flow

1. Register or log in with email and password. Receive a bearer token.
2. Upload the Form 16. It is parsed in memory, the PDF is discarded, and the user's profile for that year is saved.
3. Upload invoice PDFs one at a time. Mark1 reads what it can (seller, GSTIN, invoice number, date, total, GST, suggested category) and returns a draft. Nothing is saved yet.
4. The user corrects the draft and saves it.
5. The savings report shows tax before and after the invoices under both regimes. It shows which invoices counted, which did not and why, and how much headroom is left in each limit.

## 4. API additions

All `/api/v1/me/**` endpoints need `Authorization: Bearer <token>`. A user can only see their own data. The plan 1 endpoints stay public and stateless, so the free estimate works without an account.

| Method and path | Purpose |
|---|---|
| `POST /api/v1/auth/register` | `{email, password, name}` returns a token |
| `POST /api/v1/auth/login` | `{email, password}` returns a token |
| `GET /api/v1/me` | Account details |
| `DELETE /api/v1/me` | Delete the account and all of its data |
| `PUT /api/v1/me/years/{year}/profile` | Save or edit the tax profile |
| `GET /api/v1/me/years/{year}/profile` | Read the tax profile |
| `POST /api/v1/me/years/{year}/form16` | Parse a Form 16 and save it as the profile |
| `POST /api/v1/me/invoices/extract` | Read an invoice PDF and return a draft. Nothing is stored. |
| `POST /api/v1/me/years/{year}/invoices` | Save a confirmed invoice |
| `GET /api/v1/me/years/{year}/invoices` | List invoices |
| `DELETE /api/v1/me/years/{year}/invoices/{id}` | Delete one invoice |
| `GET /api/v1/me/years/{year}/savings` | Savings report |

## 5. Architecture changes

| Concern | Choice |
|---|---|
| Storage | Spring Data JPA with Flyway migrations. H2 file database for development, PostgreSQL in production (`postgres` profile). |
| Passwords | BCrypt hashes. Minimum 8 characters. |
| Tokens | Signed JWT (HS256), valid 7 days. The secret comes from `MARK1_JWT_SECRET`. Without it, development generates a random secret at startup, so tokens stop working after a restart. |
| Files | Form 16 and invoice PDFs are read in memory and never stored. Only the confirmed fields are saved. |
| New packages | `account` (users, auth), `profile` (saved tax profiles), `invoice` (extraction, storage, deduction mapping). |

## 6. Parser quality

The Form 16 parser now cross-checks Part B arithmetic: gross salary = 17(1) + 17(2) + 17(3); salary income = net salary + other employer − section 16 deductions; gross total income = salary + other income; taxable income = gross total income − Chapter VI-A; tax payable = tax + surcharge + cess − rebate. Fields in a failing check are marked low confidence and a warning names the check.

It has been verified against only **one** real Form 16 (new regime, part-year, previous-employer salary). More samples, especially old regime and full-year with Chapter VI-A deductions, will be added as they arrive. Each one becomes a regression test.

## 7. Privacy (DPDP Act, 2023)

- The account holder can delete everything with `DELETE /api/v1/me`.
- PAN is stored only masked (`ABCDE****F`).
- PDFs are never written to disk or logged.
- Before production: HTTPS only, encryption at rest for the PostgreSQL database, a consent screen in the app, and rate limiting on login.

## 8. Milestones (replaces plan 1 §9 from M3 on)

| # | Milestone | Done when |
|---|---|---|
| M3 | Accounts, saved profiles, invoice drafts, savings report | Tests pass for auth, per-user isolation, and savings on known numbers |
| M4 | Android: login, Form 16 upload, review, results | End-to-end on the emulator against the local backend |
| M5 | Android: invoice upload and confirm, savings report screen | Usable demo |
| M6 | More Form 16 samples as regression tests; Form 130; OCR for photos and scans | Parses every collected sample |
| M7 | Revenue model chosen and implemented | Decision recorded in a later plan file |

## 9. Open questions

1. Revenue model (free with premium, per report, or referrals; referrals need IRDAI and SEBI licensing).
2. Hosting and production database location.
3. Whether to add LTA, 80GG, and EV-loan interest in a later version.
