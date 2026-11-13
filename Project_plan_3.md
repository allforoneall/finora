# Mark1 – Plan 3: PostgreSQL, username sign-in, KYC, admin token

Changes on top of `Project_plan_2.md`.

## What changed

| Area | Plan 2 | Plan 3 |
|---|---|---|
| Database (local) | H2 file in `backend/data` | PostgreSQL 17 (Windows service `postgresql-17`, port 5432, database and role `mark1`) |
| Sign-in | Email + password | Username + password. Email is optional |
| User record | Email, name, password hash | Adds KYC: name, date of birth, mobile, PAN, Aadhaar last 4, address, KYC status |
| Tokens | User JWT (HS256, 7 days) | User JWT now carries `roles: [USER]` and `username`. New admin JWT with `roles: [ADMIN]` |
| Admin | None | `/api/v1/admin/**` endpoints for reading any user's data and reviewing KYC |

Tests still use in-memory H2 (profile `test`), so they run without PostgreSQL.

## User table (`app_user`, migration V2)

`username` (unique, stored lowercase), `email` (optional, unique), `name`, `password_hash` (BCrypt), `date_of_birth`, `phone`, `pan_encrypted`, `masked_pan`, `aadhaar_last4`, `address_line1`, `address_line2`, `city`, `state`, `pincode`, `kyc_status` (PENDING / VERIFIED / REJECTED), `kyc_note`, `kyc_updated_at`.

- The PAN is encrypted with AES-256-GCM using `MARK1_PII_KEY`. Users see only the masked form (`ABCDE****F`). The admin sees the full PAN.
- Only the last 4 digits of Aadhaar are stored. Storing the full number needs a UIDAI-approved Aadhaar Data Vault.
- When a user saves KYC, the status goes back to PENDING until an admin reviews it.
- Deleting the account removes the user's profiles and invoices (cascade).

## Tokens

The frontend sends `Authorization: Bearer <token>` on every call.

- **User token**: issued by register or login. `sub` = user id, `roles` = `[USER]`, valid 7 days. It works only on `/api/v1/me/**`.
- **Admin token**: a single long-lived JWT (365 days). `sub` = `admin`, `roles` = `[ADMIN]`, and `jti` = `MARK1_ADMIN_TOKEN_ID`. It works only on `/api/v1/admin/**`.
  - Issue it with `backend/scripts/issue-admin-token.ps1`.
  - It is accepted only while its `jti` equals the configured `mark1.admin.token-id`. Changing that value revokes it right away. Changing `MARK1_JWT_SECRET` revokes every token.
  - If `token-id` is empty, admin access is off.
  - Every admin request is logged to the `mark1.audit` logger.
  - Risk: anyone holding this token can read all users' KYC data. Keep it out of git, chat and screenshots, and rotate it if it might have leaked.

## New and changed endpoints

| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/auth/register` | `{username, password, name, email?}` |
| POST | `/api/v1/auth/login` | `{username, password}` |
| GET | `/api/v1/me` | Includes `kyc` (masked PAN) |
| PUT | `/api/v1/me/kyc` | Save KYC details |
| GET | `/api/v1/admin/users?query=&limit=` | Search by username, email or name |
| GET | `/api/v1/admin/users/{id}` | Full KYC (decrypted PAN) and years with profiles |
| PUT | `/api/v1/admin/users/{id}/kyc-status` | `{status, note?}` |
| GET | `/api/v1/admin/users/{id}/years/{year}/profile` | |
| GET | `/api/v1/admin/users/{id}/years/{year}/invoices` | |
| GET | `/api/v1/admin/users/{id}/years/{year}/savings` | |

## Configuration

`spring.profiles.default` is `local`. The `local` profile reads `backend/config/application-local.yml`, which is gitignored and holds:
- the database URL, user and password;
- `mark1.jwt.secret`;
- `mark1.pii.key`;
- `mark1.admin.token-id`.

`config/application-local.example.yml` is the template. The file is found when the app runs from either the `mark1` or the `backend` folder.

The app itself uses only PostgreSQL. H2 is a test-only dependency, used for the in-memory test database. Production uses environment variables instead: `MARK1_DB_URL`, `MARK1_DB_USER`, `MARK1_DB_PASSWORD`, `MARK1_JWT_SECRET`, `MARK1_PII_KEY`, `MARK1_ADMIN_TOKEN_ID`. Production should run with a non-`local` profile (for example `--spring.profiles.active=prod`) so that no local file is read.

## Tools installed

PostgreSQL 17.11, DBeaver Community 26.2.0, Postman 12.33.4.

## Open items

- KYC is self-declared and reviewed by an admin. Checking PAN against the Income Tax database needs a licensed KYC provider; this will be decided together with the revenue model.
- Password reset, which needs email or SMS.
- Optional: replace the single admin token with personal admin accounts once more than one person debugs production.
