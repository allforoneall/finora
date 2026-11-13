# Finora – Android app plan

**Finora** · *Finance made effortless.*

Finora is the Android front end for the Mark1 backend (`../backend`). It lets a salaried person in India sign in, load their Form 16, add qualifying bills, and see how much income tax they owe and can still save, under both the old and new regimes.

The app holds no tax logic of its own. Every figure on screen comes from the backend API, so the app and the Postman collection always agree.

---

## 1. Where things live

| Path | What |
|---|---|
| `frontend/ANDROID_PLAN.md` | This file |
| `frontend/android/` | Android Studio project (Gradle, Kotlin DSL) |
| `frontend/android/app/src/main/java/com/finora/app/` | App source |

Open `frontend/android` (not `frontend`) in Android Studio.

## 2. Technology

| Concern | Choice |
|---|---|
| Language | Kotlin 2.1 |
| UI | Jetpack Compose + Material 3, custom dark theme |
| Architecture | MVVM, single activity, Navigation Compose |
| Dependency injection | Hilt |
| Networking | Retrofit + OkHttp + kotlinx.serialization |
| Session storage | DataStore (JWT, selected tax year, "hide amounts" toggle) |
| File picking | Storage Access Framework (`OpenDocument`, `application/pdf`) |
| Min / target / compile SDK | 26 / 35 / 35 |
| Build | Gradle wrapper 8.11, Android Gradle Plugin 8.7, JDK 21 |
| Package / application id | `com.finora.app` |

## 3. Backend connection

| Build | Base URL | Cleartext HTTP |
|---|---|---|
| Debug, emulator | `http://10.0.2.2:8080/` (the host machine as seen from the emulator) | Allowed (debug-only network security config) |
| Debug, real phone | Set `finora.apiBaseUrl=http://<PC LAN IP>:8080/` in `frontend/android/gradle.properties` | Allowed |
| Release | Must be an `https://` URL | Blocked |

- Every `/api/v1/me/**` call sends `Authorization: Bearer <token>`. The token is saved after Register or Login and lasts 7 days.
- A `401` on any signed-in call clears the token and returns to the sign-in screen.
- Errors come back as `{"message": "..."}`. The app shows that message as-is.

## 4. Design language

Reference: a dark-green, glass-style finance app with a floating bottom bar. Finora keeps it minimal: one accent colour, large numbers, plenty of space, no decoration that carries no information.

| Token | Value | Used for |
|---|---|---|
| Background | `#050F0C` → `#0B2019` vertical gradient | Every screen |
| Surface | `#0F241D` at 80–90% opacity, 1 dp border `#1E3A31` | Cards, list rows |
| Surface raised | `#14302A` | Inputs, chips, icon circles |
| Accent (mint) | `#3DE0B5` | Primary buttons, active tab glow, positive amounts, selected chart bar |
| Accent deep | `#12876A` | Gradients behind the hero card and chart bars |
| Text primary | `#F2F7F5` | Headlines, amounts |
| Text muted | `#8AA39A` | Labels, timestamps |
| Negative | `#FF7A7A` | Errors, tax payable |
| Corner radius | 28 dp cards, 20 dp rows, full pill for buttons and tabs | |
| Type | System sans; amounts 34–40 sp semibold, titles 20 sp, body 14 sp | |

Patterns taken from the reference:
- Greeting header ("Good morning", name) with a round avatar and a notification-style icon button.
- A hero card with a glowing gradient showing the main number, plus an eye button to hide amounts.
- A row of four round quick-action buttons with labels underneath.
- A "Recent" list with round icon badges, title + date on the left, amount + type on the right.
- A pill segmented control (like Income / Expense) and a rounded bar chart with a value bubble over the selected bar.
- A floating pill bottom bar with three round icons (Home, Insights, Bills); the selected one glows mint.
- Hidden amounts keep their shape: ₹36,570 becomes ₹xx,xxx.

## 5. Screens

| # | Screen | Backend calls | Notes |
|---|---|---|---|
| 1 | **Welcome** | – | Finora logo, tagline, "Get started" and "I have an account" |
| 2 | **Sign in / Create account** | `POST /auth/login`, `POST /auth/register` | Username rules: 3–50 letters, digits, `.`, `-`, `_`. Password 8–128 |
| 3 | **Home** (tab) | `GET /me`, `GET /me/years/{y}/savings`, `GET /me/years/{y}/invoices` | Greeting, hero card "Estimated tax" with regime and saving, quick actions (Form 16, Add bill, Income, Ideas), recent bills. Empty state if no profile yet (404) |
| 4 | **Insights** (tab) | `GET /me/years/{y}/savings` | Segmented **Tax / Spends**. Tax: old vs new regime, recommended regime, per-section limits with progress bars. Spends: bar chart of bills by month (April → March), each bill with counted / not counted and the reason |
| 5 | **Bills** (tab) | `GET`, `POST`, `DELETE /me/years/{y}/invoices` | List and delete. "Add bill" opens screen 8 |
| 6 | **Account** (side panel, opened by tapping the avatar on Home) | `GET /me`, `PUT /me/kyc`, `GET`/`PUT /me/consents/{purpose}`, `DELETE /me` | Profile, KYC status, privacy switches, sign out, delete account |
| 7 | **Upload Form 16** | `POST /me/years/{y}/form16` | Pick PDF, optional password, shows employer, salary, tax, checks passed, warnings |
| 8 | **Add bill** | `POST /me/invoices/extract`, `POST /me/years/{y}/invoices` | Optional "Read from PDF" fills the form; user reviews, then saves. Sends the draft as `extracted` for anonymous feedback |
| 9 | **Income & deductions** | `GET`/`PUT /me/years/{y}/profile` | Manual editor for the main figures; keeps every other field of the saved profile unchanged |
| 10 | **Ideas** | `GET /me/years/{y}/opportunities` | Unused deduction room with the real saving after picking the cheaper regime, documents to upload, and the official benefits list with source links |
| 11 | **KYC** | `PUT /me/kyc` | Name, date of birth, mobile, PAN, Aadhaar last 4, address |

A tax-year chip (FY 2023-24, FY 2024-25, FY 2025-26, TY 2026-27) on Home and Insights changes the year for every screen. The choice is remembered.

## 6. Code layout

```
com.finora.app
├── FinoraApp.kt                 // @HiltAndroidApp
├── MainActivity.kt              // single activity, edge-to-edge
├── data
│   ├── api/                     // Retrofit interface, DTOs, auth interceptor, error parsing
│   ├── session/                 // DataStore: token, year, hide amounts
│   └── FinoraRepository.kt      // one place that calls the API and maps errors to messages
├── di/                          // Hilt modules (OkHttp, Retrofit, Json)
└── ui
    ├── theme/                   // colours, type, shapes
    ├── components/              // GlassCard, PillButton, SegmentedControl, BarChart, BottomBar, ...
    ├── navigation/              // routes + NavHost
    ├── auth/  home/  insights/  bills/  account/  form16/  profile/  ideas/
    └── util/                    // ₹ formatting (Indian grouping 1,23,456), dates
```

Each screen has a `ViewModel` exposing one immutable `UiState` as `StateFlow`; screens are stateless composables that render it.

## 7. Privacy rules in the app

- The Form 16 password is sent once with the upload and never stored.
- PDFs are read from the picker straight into the request body; the app writes no copies.
- PAN is shown only in masked form.
- The JWT is kept in app-private DataStore and removed on sign out, on a `401`, and on account deletion.
- `android:allowBackup="false"`, so the token is not copied into cloud backups.
- Training and analytics consents are off until the user turns them on in Account → Privacy.

## 8. How to build and run

1. Start the backend (`../README.md`, section 3). Check <http://localhost:8080/actuator/health>.
2. Open `frontend/android` in Android Studio, let Gradle sync, choose an emulator (API 26+), press **Run**.

From a terminal:

```powershell
cd C:\Users\satvi\Documents\mark1\frontend\android
.\gradlew.bat assembleDebug
# APK: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat installDebug    # with an emulator or phone connected
```

`local.properties` (gitignored) must point at the SDK: `sdk.dir=C\:\\Users\\satvi\\AppData\\Local\\Android\\Sdk`. Android Studio creates it automatically.

### On a real phone, with this PC as the server

The PC must be on, with PostgreSQL, MongoDB and the backend running.

**Over USB or Wireless debugging (recommended)**

1. On the phone, turn on developer options: **Settings → About phone → tap Build number 7 times**.
2. Turn on debugging, using either method:
   - **USB debugging**: connect the cable and accept the "Allow USB debugging" prompt.
   - **Wireless debugging** (Android 11+; the phone and PC must be on the same Wi-Fi): run `adb pair <ip>:<port>` with the pairing code, then `adb connect <ip>:<port>`.
3. Run `.\run-on-phone.ps1` from `frontend/android`.

`adb reverse` maps the phone's `localhost:8080` to this PC. No firewall or router changes are needed, and the data never leaves the cable or the local link. After the phone reconnects, run `adb reverse tcp:8080 tcp:8080` again.

**Over Wi-Fi, without adb**

1. In an administrator PowerShell, allow the backend through Windows Firewall, on private networks only:
   `New-NetFirewallRule -DisplayName "Finora backend 8080" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow -Profile Private`
2. Run `.\run-on-phone.ps1 -Wifi`. The app is built with this PC's current Wi-Fi IP, so rebuild if the IP changes.

Guest or office Wi-Fi often blocks devices from reaching each other; use the USB method there. Both methods send plain HTTP, which only debug builds allow. Never expose port 8080 to the internet like this. A public server needs HTTPS and a release build (`finora.releaseApiBaseUrl`).

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| A1 | Project skeleton, theme, navigation, bottom bar | `assembleDebug` succeeds, app opens on the emulator |
| A2 | Sign in, create account, session, 401 handling | Register → Home on the emulator against the local backend |
| A3 | Home, Insights, Bills, Form 16 upload, Add bill | Upload the sample Form 16 and see new-regime tax 36,570 for FY 2024-25 |
| A4 | Income editor, Ideas, Account, KYC, consents | Every Postman "Me" request has a matching screen |
| A5 | Polish: loading and error states, empty states, app icon, release config with HTTPS | Usable demo |

## 10. Later

- Biometric unlock before showing amounts.
- Encrypted token storage (Android Keystore).
- Offline cache of the last savings report.
- Light theme.
