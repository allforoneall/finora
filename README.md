# Mark1 – Income tax calculator and savings advisor (India)

Mark1 reads a Form 16, works out tax under the old and new regimes, stores qualifying invoices (insurance, tuition, NPS, home loan, rent, donations), and reports how much tax a user can save.

| Folder | What it is |
|---|---|
| `backend/` | Spring Boot 3.5 API (Java 21, Maven, PostgreSQL, MongoDB) |
| `postman/` | Postman collection covering every endpoint |
| `frontend/android/` | **Finora**, the Android app (Kotlin, Jetpack Compose). Plan and run steps: `frontend/ANDROID_PLAN.md` |
| `deploy/` | Production setup with Docker Compose: on this PC through Cloudflare Tunnel, or on Oracle Cloud Always Free. Guide: `deploy/README.md` |
| `PROJECT_PLAN.md`, `PLAN_CHANGES.md`, `Project_plan_2.md` … `Project_plan_5.md` | The plan and each change to it, in order |

---

## 1. What must be installed

| Tool | Version | Check |
|---|---|---|
| JDK | Temurin 21 | `java -version` |
| Maven | 3.9+ (or use `mvnw.cmd` in `backend`) | `mvn -version` |
| PostgreSQL | 17, Windows service `postgresql-17` on port 5432 | `Get-Service postgresql-17` |
| MongoDB | 9.0, Windows service `MongoDB` on 127.0.0.1:27017 | `Get-Service MongoDB` |
| mongosh and MongoDB Compass | any recent | `mongosh --version` |
| IntelliJ IDEA | any recent | |
| Postman | any recent | |
| DBeaver | Community | |

On a new machine: `winget install MongoDB.Server MongoDB.Shell MongoDB.Compass.Full`.

If `java` is not found in a new terminal, run:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:USERPROFILE\Tools\apache-maven-3.10.0\bin;" + $env:Path
```

## 2. One-time setup

The database `mark1` and its login role `mark1` already exist on this machine. On a new machine, create them first:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -h localhost -c "CREATE ROLE mark1 LOGIN PASSWORD 'choose-a-password';" -c "CREATE DATABASE mark1 OWNER mark1;"
```

Local settings live in `backend/config/application-local.yml`. This file is gitignored and is never committed. On a new machine, copy `backend/config/application-local.example.yml` to that name and fill in:

- the database password;
- `mark1.jwt.secret`: at least 32 random bytes;
- `mark1.pii.key`: exactly 32 random bytes, base64 (used to encrypt PAN);
- `mark1.admin.token-id`: any random string; change it to revoke the admin token.

You can generate a random base64 value with:

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

Tables are created automatically by Flyway when the backend starts (`backend/src/main/resources/db/migration`).

MongoDB needs no setup. The backend creates the `mark1` database, the `form16_training` collection and its indexes on first use. The address is `spring.data.mongodb.uri` (default `mongodb://127.0.0.1:27017/mark1`, or set `MARK1_MONGO_URI`). On this machine, MongoDB accepts connections only from this machine and requires a password. The credentials are in the gitignored files:

- `backend/config/application-local.yml`: the app user `mark1` (in `spring.data.mongodb.uri`) and, in the top comment, the administrator `mark1admin`;
- `backend/config/application-local-test.yml`: the same app user for the `mark1_test` database used by tests.

The `mark1` user can only read and write `mark1` and `mark1_test`. Both users log in against the `admin` database, so connection strings need `?authSource=admin`. To set this up on a new machine:

```powershell
mongosh --eval "db.getSiblingDB('admin').createUser({user:'mark1', pwd:'choose-a-password', roles:[{role:'readWrite', db:'mark1'}, {role:'readWrite', db:'mark1_test'}]})"
```

Then add `security:` / `  authorization: enabled` to `C:\Program Files\MongoDB\Server\9.0\bin\mongod.cfg`, run `Restart-Service MongoDB` as administrator, and change the URI to `mongodb://mark1:choose-a-password@127.0.0.1:27017/mark1?authSource=admin` in `application-local.yml`.

### How PostgreSQL, MongoDB and the code fit together

| Kept in | What | Why |
|---|---|---|
| PostgreSQL | users, KYC, each user's encryption key (`user_data_key`), consents, tax profiles, invoices, anonymous feedback | Relational data with foreign keys and transactions |
| MongoDB | `form16_training`: one document per user per year with the encrypted PDF, the complete parser JSON and the profile the user confirmed | Large, nested documents whose shape changes as the parser changes |

- The link is `userId` in MongoDB, which is `app_user.id` in PostgreSQL. There is no foreign key across the two databases, so the code enforces the rules:
  - A copy is written only if the `consent` row in PostgreSQL allows it (`TrainingStore.storeIfConsented`).
  - The PDF and the identity fields (names, PANs, TAN, certificate number) are encrypted with the user's key from PostgreSQL. Salary, deduction and tax figures, confidence scores and checks are stored as plain fields so they can be queried.
  - Withdrawing consent deletes the user's MongoDB documents (`ConsentService.set`). Deleting the account deletes them too (`AccountService.delete`). If MongoDB is down at that moment, the copies stay unreadable because the user's key is deleted from PostgreSQL, and MongoDB still removes them at `expiresAt`.
  - A TTL index on `expiresAt` makes MongoDB delete each copy after the retention period (`mark1.training.retention`, default 365 days).
- Code: Spring Data JPA repositories (`extends JpaRepository`) talk to PostgreSQL. `Form16TrainingRepository extends MongoRepository` talks to MongoDB. Both are wired by Spring Boot from `application.yml`. The classes are in `backend/src/main/java/com/mark1/tax/training`.
- If MongoDB is down, the app still starts and uploads still work, but `storedForTraining` is `false` and `/actuator/health` shows `DOWN`.

### Local credentials (this machine only)

> These are local development values. Remove this section before putting the project in git or sharing it. If they ever leak, change them in `backend/config/application-local.yml` and in PostgreSQL.

| What | Value |
|---|---|
| PostgreSQL superuser | user `postgres`, password `__SUPER_PW__` |
| App database (DBeaver / backend) | host `localhost`, port `5432`, database `mark1`, user `mark1`, password `__APP_PW__` |
| Form 16 PDF password (`F16_FY2024-25_ZE2524 (1).pdf`) | `__F16_PW__` |
| Postman `password` variable (test users) | `password123` |
| Admin token (paste into Postman `adminToken`, expires __ADMIN_EXP__) | see below |

```text
__ADMIN_TOKEN__
```

The admin token stops working if `mark1.admin.token-id` or `mark1.jwt.secret` in `application-local.yml` changes. Run `backend\scripts\issue-admin-token.ps1` to get a new one.

---

## 3. Start the backend

### Option A – IntelliJ

1. **File → Open** and choose the `backend` folder (not `mark1`).
2. Open the **Maven** tool window on the right and click **Reload All Maven Projects**. Wait for indexing to finish. Without this step, IntelliJ shows classes as missing.
3. Check **File → Project Structure → Project → SDK** is **21**.
4. Run `src/main/java/com/mark1/tax/Mark1Application.java`. The working directory can be either `mark1` or `backend`; `config/application-local.yml` is found from both.

### Option B – terminal

```powershell
cd C:\Users\satvi\Documents\mark1\backend
.\mvnw.cmd spring-boot:run
```

The server is ready when the log shows `Tomcat started on port 8080`.

---

## 4. Check the complete project, step by step

### Step 1 – Server is up

Open <http://localhost:8080/actuator/health>. Expected: `{"status":"UP"}`.

### Step 2 – Browse the API

Open <http://localhost:8080/swagger-ui.html> to see every endpoint with its request and response format.

### Step 3 – Import the Postman collection

1. In Postman choose **Import** and pick `postman/Mark1.postman_collection.json`.
2. Click the collection, open the **Variables** tab, and check `baseUrl` is `http://localhost:8080`.
3. Set `form16Password` to your Form 16 password in the **Current value** column only. That column is not exported or shared.

Requests are grouped as **Health**, **Auth**, **Me** (needs a user token), **Admin** (needs the admin token), **Tax (public)** and **Form 16 (public)**.

### Step 4 – Try the tax engine without an account

1. **Tax (public) → Calculate tax**. It returns old- and new-regime tax and `recommendedRegime`. The sample body uses the figures from the real Form 16, so the new-regime `totalTaxLiability` should be **36570**.
2. **Tax (public) → Recommendations**. It suggests ways to save (80C, NPS, 80D, HRA) with the tax saved by each.
3. **Tax (public) → Tax rules for a year**. It shows slabs and limits. Supported years: `fy2023-24`, `fy2024-25`, `fy2025-26`, `ty2026-27`.
4. **Form 16 (public) → Parse Form 16**. In the Body tab, choose your Form 16 PDF for `file`. The response includes:
   - every extracted figure, each with a `confidence` score;
   - `checks`: arithmetic cross-checks. With the sample Form 16, all 10 should have `passed: true`;
   - `warnings`, for example salary from another employer;
   - `suggestedProfile`, ready to paste into Calculate tax.

   Nothing is saved.

### Step 5 – Create a user account

1. **Auth → Register**. If `username` is empty, a unique one is generated. Email and an Indian mobile number are required. The token and `userId` are saved into the collection variables automatically. Expected: **201**.
2. **Auth → Login**. Same username (or email) and password. Expected: **200**.
3. **Me → Account → Get my account**. Shows the user with `kyc.status = PENDING`, `emailVerified = false` and the mobile number as `+91…`.
4. **Auth → Forgot password (send code)**, then copy the 6-digit code into the `otpCode` variable and run **Auth → Reset password with code**. Expected: **202**, then **204**. Without an SMTP server, the local profile writes the code to the backend log (`DEV ONLY, email not sent`).

To send real emails, set `SPRING_MAIL_HOST`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` and `MARK1_MAIL_FROM` (port 587 with STARTTLS by default; `SPRING_MAIL_PORT` to change it). In `deploy/.env` the names are `SMTP_HOST`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM`. A Gmail account with an app password, or the free tier of Brevo, is enough to start.

Codes by SMS are refused with **503** until a provider is added: implement `com.mark1.tax.otp.SmsSender` as a `@Primary` bean. Indian SMS needs a DLT-registered sender ID and template, which the provider (MSG91, 2Factor, Twilio, ...) helps set up; every provider charges per message.

### Step 6 – Save KYC details

1. **Me → Account → Save my KYC**. Expected: **200**.
2. The response shows only the masked PAN (`ABCPK****F`). The full PAN is stored encrypted.
3. `kyc.panCheck` shows how far the PAN was checked:
   - `FORMAT_ONLY`: the PAN is well formed and its 4th letter is `P` (an individual). This is the default.
   - `VERIFIED`: the PAN, name and date of birth match Income Tax records.
   - `UNCHECKED`: the verification provider was down when the KYC was saved.
4. A PAN of a company, firm, HUF or trust (4th letter not `P`) returns **422**. So does a PAN whose name or date of birth doesn't match Income Tax records, once a provider is configured.
5. Only the last 4 digits of Aadhaar are accepted.

Checking against Income Tax records needs a provider (Protean, or a licensed KYC API such as Surepass, Signzy or IDfy). To add one, implement `com.mark1.tax.pan.PanVerifier`, annotate it with `@ConditionalOnProperty(prefix = "mark1.pan", name = "verifier", havingValue = "<name>")`, and set `mark1.pan.verifier: <name>`. The provider sends PAN, name and date of birth outside Finora, so add a consent purpose for it before turning it on.

### Step 7 – Save the tax profile

Do either one:

- **Me → Profile → Upload Form 16 and save profile**: choose the PDF. It reads the Form 16 and saves the profile for `{{year}}` (default `fy2024-25`). A Form 16 for a different year returns **422**.
- **Me → Profile → Save profile manually**: send the figures yourself.

Then run **Get saved profile** to confirm.

### Step 8 – Add invoices

1. Optional: **Extract invoice from PDF (not saved)**. Upload an invoice PDF to get a draft (seller, GSTIN, amount, GST, category) with confidence scores. Correct it, then send it with Add invoice.
2. Run the three **Add invoice** requests (health insurance, home-loan interest, donation). Each returns **201**.
3. **List invoices** shows them.

Notes:
- GST paid on ordinary purchases (phones, clothes and so on) never reduces income tax for individuals. Such invoices are stored with category `OTHER` and are not counted.
- Set `declaredToEmployer: true` if the amount is already in your Form 16, so it is not counted twice.

### Step 9 – See how much tax you can save

**Me → Savings report**. It shows:
- tax before and after the invoices, under both regimes;
- `totalSaving` and `recommendedRegime`;
- a per-section summary with limits and remaining headroom;
- for every invoice, whether it was counted and why.

If the new regime is still cheaper, the saving is 0 and a note explains why.

### Step 10 – Find what else you could claim

1. **Me → Opportunities → Tax-saving opportunities**. For each unused deduction (80C, own NPS, health insurance, HRA, home-loan interest, education loan), employer NPS and meal vouchers, it shows:
   - `unusedLimit`: how much room is left after your Form 16 and invoices;
   - `oldRegimeSaving`: what it would save under the old regime;
   - `bestTaxSaving`: what it really saves once the cheaper regime is picked. This is 0 when the new regime stays cheaper anyway;
   - `documentsToUpload` and the `invoiceCategory` to use.
2. `otherBenefits` lists the official benefits for that year by what you buy, sell or spend on, each with its government source link.
3. **Tax (public) → Tax benefits catalog** shows the same catalog without an account. Change `type` to `BUY`, `SELL`, `SPEND`, `FOOD`, `GIFT`, `SAVE`, `SALARY` or `NONE`. With `year=ty2026-27` and `type=FOOD` you get the ₹200-per-meal rule, valid under both regimes from 1 April 2026. With `fy2024-25` you get the old ₹50 rule, which applies to the old regime only.

### Step 11 – Consent, encrypted Form 16 copies and feedback

Nothing is kept for training unless the user agrees.

1. **Me → Privacy → List consents**: both purposes start as `granted: false`.
2. Upload a Form 16 (Step 7). The response has `storedForTraining: false`.
3. Run **Allow Form 16 training**, then upload again. Now `storedForTraining: true`. **My stored Form 16 copies** lists one copy per year, with its expiry date (365 days by default, `mark1.training.retention`) and `confirmed: false`. It also saves the copy's id into the `trainingId` variable.
4. Run **Save profile manually** (change a figure if the extraction was wrong). **My stored Form 16 copies** now shows `confirmed: true`: what you saved is stored next to the parser output as the correct answer.
5. Look at it in MongoDB (Step 15). `encryptedPdf` and `encryptedIdentity` are unreadable ciphertext, sealed with the user's own key from PostgreSQL `user_data_key`, and that key is itself encrypted with `mark1.pii.key`. `extracted` and `confirmed` are readable figures without names or PANs.
6. Admin:
   - **Training - full JSON** returns the complete parser output for `trainingId`, with the identity fields decrypted, plus the confirmed profile (audited).
   - **Training - parser evaluation** re-reads every confirmed copy with the current parser and compares each field with what the user saved. It reports accuracy per field and per Form 16 layout, plus the mismatches to fix.
   - **Training - download decrypted PDF** returns one copy (audited).
7. Run **Allow product analytics**, upload again, then edit and re-save the profile with **Save profile manually**. Admin **Analytics - extraction feedback** shows which fields users corrected. Only the field name and values are stored, never the user id. **Record recommendation event** works the same way.
8. Send **Allow Form 16 training** with `"granted": false`. All of that user's documents are deleted from MongoDB at once.

### Step 12 – Check that users are isolated

1. Clear the `username` variable and run **Register** again. This creates a second user and switches the token to that user.
2. **List invoices** should now be empty.
3. **Delete invoice** with the first user's `invoiceId` should return **404**.

### Step 13 – Admin access

1. Create an admin token. The backend can be running or stopped:

   ```powershell
   cd C:\Users\satvi\Documents\mark1\backend
   .\scripts\issue-admin-token.ps1
   ```

   It prints `ADMIN TOKEN (expires ...)` followed by the token.
2. Paste the token into the `adminToken` variable in Postman (**Current value** only). Anyone holding it can read every user's KYC, so never commit or share it.
3. Set `userId` to the user you want to inspect, or keep the one saved by Register.
4. Run the **Admin** requests:
   - **Search users**: matches username, email or name.
   - **Get user with full KYC**: includes the decrypted PAN and the years that have profiles.
   - **Review KYC**: set `VERIFIED` or `REJECTED`. The user then sees the new status in **Get my account**.
   - **User profile / invoices / savings report** for any year.
5. Security checks:
   - A user token on an Admin request returns **403**.
   - The admin token on a **Me** request returns **403**.
   - Every admin request is written to the server log under `mark1.audit`.
6. To revoke the admin token, change `mark1.admin.token-id` in `application-local.yml` and restart the server.

### Step 14 – Look at the data in DBeaver

1. **Database → New Database Connection → PostgreSQL**.
2. Host `localhost`, port `5432`, database `mark1`, user `mark1`, password from `backend/config/application-local.yml` (the `spring.datasource.password` value).
3. Open **mark1 → Schemas → public → Tables**:
   - `app_user`: users and KYC. `pan_encrypted` holds only ciphertext and `masked_pan` the masked copy. There are no plain-text passwords, only `password_hash`.
   - `tax_profile`: one saved profile per user per year.
   - `invoice`: the user's invoices.
   - `consent`: who agreed to what, and when.
   - `user_data_key`: one encrypted key per user. It opens that user's MongoDB documents.
   - `extraction_feedback`, `recommendation_event`: anonymous rows without a user id.
   - `flyway_schema_history`: the migrations that have run (V1 to V4; V4 removed the old PostgreSQL copy table).

### Step 15 – Look at the training data in MongoDB

**MongoDB Compass** (GUI):

1. Open Compass and click **Add new connection**. Paste the `uri` value from `backend/config/application-local.yml` (`mongodb://mark1:<password>@127.0.0.1:27017/mark1?authSource=admin...`), then click **Connect**. To manage users, connect as `mark1admin` instead.
2. Open **mark1 → form16_training**. Each document is one user's Form 16 for one year.
3. `userId` is the `id` of the user in PostgreSQL `app_user`. To see whose it is, run `select id, username from app_user where id = <userId>;` in DBeaver.
4. In the **Indexes** tab you see `user_year` (unique, one copy per user per year) and `expires_at_ttl` (MongoDB deletes the document at `expiresAt`).
5. Filter examples for the **Filter** box:
   - `{ "confirmed": { "$ne": null } }`: copies the user has reviewed, used for the parser evaluation.
   - `{ "extracted.warnings.0": { "$exists": true } }`: copies where the parser raised a warning.
   - `{ "layout": "383658eebd015b66" }`: every copy with the same Form 16 layout.

**mongosh** (terminal):

```powershell
$mongo = "<the uri value from application-local.yml>"
mongosh $mongo --eval "db.form16_training.find({}, {encryptedPdf: 0, encryptedIdentity: 0}).limit(5)"
mongosh $mongo --eval "db.form16_training.aggregate([{`$group: {_id: '`$layout', copies: {`$sum: 1}, confirmed: {`$sum: {`$cond: [{`$ne: ['`$confirmed', null]}, 1, 0]}}}}])"
```

The second command counts copies and confirmed copies per Form 16 layout. That shows which layouts need more examples.

### Step 16 – Delete the account

**Me → Account → Delete my account** returns **204**. The user's profiles, invoices, consents and key are deleted from PostgreSQL, and their training documents are deleted from MongoDB. Logging in again returns **401**.

---

## 5. Run the automated tests

```powershell
cd C:\Users\satvi\Documents\mark1\backend
.\mvnw.cmd test
```

Tests use an in-memory H2 database instead of PostgreSQL, so PostgreSQL does not need to be running. MongoDB **must** be running: tests use the separate database `mark1_test` (override with `MARK1_TEST_MONGO_URI`). Expected: `Tests run: 59, Failures: 0, Skipped: 2`. The skipped tests need real Form 16 PDFs, set up as shown below.

To also test against real Form 16 PDFs (they never go into the code or git):

```powershell
$env:MARK1_FORM16 = "C:\Users\satvi\Documents\mark1\F16_FY2024-25_ZE2524 (1).pdf"
$env:MARK1_FORM16_PASSWORD = "<your Form 16 password>"
$env:MARK1_AFCAO_FORM16 = "<path to an Indian Air Force Form 16 PDF>"
$env:MARK1_AFCAO_FORM16_PASSWORD = "<its password>"
.\mvnw.cmd test
```

### Supported Form 16 layouts

| Layout | Recognised by | Notes |
|---|---|---|
| TRACES (most private employers) | `PART B` and the standard TRACES labels | Amounts with paise (`219336.00`); annexure / Form 12BA for basic pay |
| Indian Air Force (AFCAO) | `INDIAN AIR FORCE`, `AFCAO`, or "Opted for Old Tax Regime" with "Total Salary Received from current Employer" | Whole-rupee amounts padded with asterisks (`**42087`); basic pay and DA from Note 1; age group from the date of birth; 80C payments kept for the old-regime comparison even when the new regime gave no deduction |

Both readers run the same kind of cross-checks (for example gross total income − Chapter VI-A = taxable income, quarterly TDS = total TDS) and lower the confidence of any figure that does not add up. Other layouts (Army, Navy, state governments) are not recognised yet: upload returns 422 and the values can be entered manually.

---

## 6. Endpoint summary

| Method | Path | Auth |
|---|---|---|
| GET | `/actuator/health` | none |
| POST | `/api/v1/tax/calculate`, `/api/v1/tax/recommendations` | none |
| GET | `/api/v1/tax/rules/{year}` | none |
| POST | `/api/v1/form16/parse` | none |
| POST | `/api/v1/auth/register`, `/api/v1/auth/login` | none |
| POST | `/api/v1/auth/password/forgot`, `/api/v1/auth/password/reset` | none |
| GET / DELETE | `/api/v1/me` | user |
| PUT | `/api/v1/me/password` | user |
| POST | `/api/v1/me/verification/{email\|sms}` · `/confirm` | user |
| PUT | `/api/v1/me/kyc` | user |
| GET / PUT | `/api/v1/me/years/{year}/profile` | user |
| POST | `/api/v1/me/years/{year}/form16` | user |
| POST | `/api/v1/me/invoices/extract` | user |
| POST / GET | `/api/v1/me/years/{year}/invoices` | user |
| DELETE | `/api/v1/me/years/{year}/invoices/{id}` | user |
| GET | `/api/v1/me/years/{year}/savings` | user |
| GET | `/api/v1/me/years/{year}/opportunities` | user |
| POST | `/api/v1/me/years/{year}/recommendations/events` | user |
| GET | `/api/v1/me/consents` · PUT `/api/v1/me/consents/{purpose}` | user |
| GET | `/api/v1/me/form16-documents` · DELETE `/{id}` | user |
| GET | `/api/v1/tax/benefits?year=&type=` | none |
| GET | `/api/v1/pincodes/{pin}` (district and state from India Post; needs internet) | none |
| GET | `/api/v1/admin/training/form16` · `/{id}` · `/{id}/pdf` · `/evaluation` | admin |
| GET | `/api/v1/admin/analytics/recommendations` · `/feedback` | admin |
| GET | `/api/v1/admin/users`, `/api/v1/admin/users/{id}` | admin |
| PUT | `/api/v1/admin/users/{id}/kyc-status` | admin |
| GET | `/api/v1/admin/users/{id}/years/{year}/profile` · `/invoices` · `/savings` | admin |

Send tokens as `Authorization: Bearer <token>`. User tokens last 7 days and admin tokens 365 days. Changing or resetting the password, or deleting the account, makes all of that user's earlier tokens return 401.

Abuse limits: `/api/v1/auth/**` accepts 30 requests a minute per IP (`mark1.security.auth-requests-per-minute`); 5 wrong passwords in a row lock an account for 15 minutes; one-time codes last 10 minutes and 5 guesses, with at most one code a minute and 5 an hour per account. All of these answer **429** with a `Retry-After` header and `"code": "RATE_LIMITED"`.

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| IntelliJ shows classes or imports as missing | Maven tool window → **Reload All Maven Projects**, then **File → Invalidate Caches** if needed |
| `Connection refused` to PostgreSQL | Start the service: `Start-Service postgresql-17` (run as administrator) |
| `password authentication failed for user "mark1"` | The password in `config/application-local.yml` does not match the database role |
| Log says `MARK1_JWT_SECRET is not set`, or `password authentication failed` with an empty password | The app did not find `backend/config/application-local.yml`. Check the file exists, and run from the `mark1` or `backend` folder |
| `Invalid JDBC URL: jdbc:h2:...` | You are running an old build. Reload Maven in IntelliJ and run again; the app now uses only PostgreSQL (H2 is for tests) |
| `Port 8080 already in use` | Another backend is still running. Stop it, or find it with `Get-NetTCPConnection -LocalPort 8080` |
| Admin request returns 401 | The token was issued with a different `token-id` or JWT secret. Issue a new one |
| Form 16 upload returns 400 | Wrong PDF password |
| Form 16 upload returns 422 | The PDF is not a TRACES or Air Force Form 16, or it is for a different year than `{{year}}` (an Air Force Form 16 for FY 2023-24 needs `year` = `fy2023-24`) |
| `Tomcat started` appears but requests return 401 | The request needs a token. Run **Auth → Register** or **Login** first |
| `storedForTraining: false` even with consent, health shows `DOWN`, or 503 "A database is unavailable" | MongoDB is not running: `Start-Service MongoDB` (run as administrator) |
| Tests fail with `Timed out ... 127.0.0.1:27017` | Start MongoDB; the tests need it |
| `Command ... requires authentication` or `Authentication failed` | The MongoDB URI has no or a wrong password. Check `application-local.yml` (app) or `application-local-test.yml` (tests), including `?authSource=admin` |
| `relation "form16_document" does not exist` | An old build is running. Restart the backend so it uses MongoDB |

---

## 8. Privacy rules in this project

- Invoice PDFs are read in memory and never stored. A Form 16 PDF and its complete parser JSON are stored in MongoDB only with the user's `FORM16_TRAINING` consent. The PDF and the identity fields are encrypted with that user's own key (AES-256-GCM, bound to the user id). The copy is deleted when the user withdraws consent, deletes their account, or the retention period ends. The PDF password is never stored.
- Correction feedback and recommendation events need `PRODUCT_ANALYTICS` consent and are stored without user ids.
- PAN is stored encrypted (AES-256-GCM). Users see only the masked form.
- Mobile number, date of birth, address lines and Aadhaar last 4 are also stored encrypted with the same key (`enc:` prefix in `app_user`). Rows saved before this was added are encrypted at the next startup. Email, username and name stay readable because sign-in, password reset and admin search look them up.
- Only the last 4 digits of Aadhaar are stored.
- Passwords are stored only as BCrypt hashes (cost 12). They need at least 8 characters with a letter and a number, and may not be a common password or contain the username or email.
- One-time codes are stored only as an HMAC keyed by `MARK1_PII_KEY` and are bound to the email or number they were sent to.
- Real Form 16 files (`F16_*.pdf`) and `config/application-local.yml` are gitignored.
- Tax figures are estimates. Confirm with a Chartered Accountant or the e-filing portal before filing.
