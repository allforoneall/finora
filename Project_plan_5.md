# Mark1 – Project plan 5: Form 16 training data in MongoDB

Follows `Project_plan_4.md`. Plan 4 kept the encrypted Form 16 PDF and the suggested profile in the PostgreSQL table `form16_document`. This plan moves training copies to MongoDB and keeps the **complete** parser output, so the parser can be measured and improved from real documents.

## Why two databases

| Kept in | Data | Reason |
|---|---|---|
| PostgreSQL | users, KYC, per-user data keys, consents, tax profiles, invoices, anonymous feedback and events | Relational data, foreign keys, transactions; it stays the source of truth |
| MongoDB | `form16_training` collection | Large nested documents (the full `ExtractedForm16` with confidence scores, checks, TDS quarters and warnings) whose shape changes whenever the parser changes; no migration needed per change |

## MongoDB document (`form16_training`)

| Field | Content |
|---|---|
| `_id` | MongoDB ObjectId (returned as `id` in the API) |
| `userId` | `app_user.id` in PostgreSQL |
| `taxYear`, `layout` | Year and the layout fingerprint (no personal data) |
| `encryptedPdf` | Unlocked PDF, AES-256-GCM with the user's data key, bound to the user id |
| `extracted` | Complete parser output **without** identity fields; plain BSON so it can be queried and aggregated |
| `encryptedIdentity` | `employerName`, `employerTan`, `employerPan`, `employeeName`, `employeePan`, `maskedPan`, `certificateNumber`, sealed with the user's key |
| `confirmed`, `confirmedAt` | The profile the user saved after reviewing; the label the parser is scored against. Cleared on a new upload |
| `sizeBytes`, `createdAt`, `expiresAt` | `expiresAt` = upload time + `mark1.training.retention` (365 days) |

Indexes: unique `{userId, taxYear}` (one copy per user per year) and TTL on `expiresAt` (MongoDB deletes the document itself; the old scheduled purge job is removed). Indexes are created when the app is ready, and again before a save if MongoDB was down at start-up.

PDFs above 10 MB are not kept, so a document stays under MongoDB's 16 MB limit.

## How the two databases stay consistent

There is no cross-database foreign key or transaction. The code enforces these rules:

1. **Write**: only if the PostgreSQL `consent` row allows `FORM16_TRAINING`. Written after the profile is saved; if MongoDB fails, the upload still succeeds with `storedForTraining: false`.
2. **Confirm**: `PUT /me/years/{year}/profile` sets `confirmed` on that year's document.
3. **Withdraw consent**: deletes the user's documents. If MongoDB is down, the request fails and the consent stays granted, so the two never disagree.
4. **Delete account**: deletes the documents, then the PostgreSQL user (which cascades to the data key). If MongoDB is down, the documents are left behind but cannot be decrypted because the key is gone (crypto-shredding), and the TTL removes them.
5. **MongoDB down**: the app still starts; `/actuator/health` is `DOWN`; endpoints that need MongoDB return 503.

## Code

- `pom.xml`: `spring-boot-starter-data-mongodb`.
- `application.yml`: `spring.data.mongodb.uri` (`MARK1_MONGO_URI`, default `mongodb://127.0.0.1:27017/mark1?serverSelectionTimeoutMS=5000`).
- `training/Form16Training` (`@Document`), `Form16TrainingRepository extends MongoRepository`, `TrainingIndexes`, `TrainingStore` rewritten for MongoDB.
- New admin endpoint `GET /api/v1/admin/training/form16/{id}`: complete JSON with identity fields decrypted, plus the confirmed profile (audited).
- Document ids in `/me/form16-documents/{id}` and admin training endpoints are now strings.
- `V4__form16_training_moves_to_mongodb.sql` drops `form16_document`.
- Evaluation now scores only documents the user has confirmed, against the `confirmed` profile stored with them.
- Tests use the local MongoDB database `mark1_test` (`MARK1_TEST_MONGO_URI` to override).

## Local setup

MongoDB 9.0 Community as the Windows service `MongoDB` on 127.0.0.1:27017, plus mongosh and MongoDB Compass. Authentication is off locally (it only listens on this machine). The README explains how to turn it on.

## Next steps

- Use the confirmed copies to tune `Form16Parser` per layout, and check each parser change with the evaluation endpoint before releasing it.
- Turn on MongoDB authentication and TLS before any shared or hosted deployment.
- If the collection grows large, stream the evaluation instead of loading every document.
