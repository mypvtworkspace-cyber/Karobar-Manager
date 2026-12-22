# PHASE 2 — TEST AND VERIFICATION REPORT

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Execution Date:** 2026-12-12

---

## 1. Test Environment & Constraints

| Dimension | Actual Environment Capability | Audit Classification |
|---|---|---|
| **Local JVM Unit Tests** | JDK + JUnit 4 + Kotlin Coroutines Test | **PASS** |
| **Android Robolectric Tests (UI + Room)** | Robolectric SDK 36 (Phone `w412dp-h915dp`, Tablet `w900dp-h1000dp`) | **PASS** |
| **Firestore Security Rules Emulator** | Local Firebase Firestore Emulator (`127.0.0.1:8085`) + Node `--test` | **PASS** |
| **Gradle Build & Android Lint** | `./gradlew assembleDebug :app:lintDebug` + `compile_applet` | **PASS** |
| **Physical Device / ADB Instrumentation** | Container has NO `adb`, NO physical device, NO local Android Emulator | **NOT RUN (Environment Constraint)** |
| **Signed Release APK/AAB** | `my-upload-key.jks` / keystore credentials not present in container | **BLOCKED (Owner Keystore Required)** |

---

## 2. Android Unit & Robolectric Test Results (`./gradlew :app:testDebugUnitTest --rerun-tasks`)

| Test Suite | Tests Run | Passed | Failed | Skipped | Duration | Scope Covered |
|---|---|---|---|---|---|---|
| `DomainAndFinancialUnitTest` | 8 | 8 | 0 | 0 | 0.038s | `MoneyUtils` paisa formatting/rounding; split payment mismatch rejection; negative-stock block vs override; pack-to-base multiplier math; P&L gross/net profit; loyalty score/tier ranking; 3-day announcement clamp/expiry; wholesaler sponsored-first + rating sort & self-rating block. |
| `RoomAndUiIntegrationRobolectricTest` | 8 | 8 | 0 | 0 | 1.671s | Atomic Room `commitSaleAtomically` stock/khata update; duplicate `clientRequestId` prevention; atomic `returnSaleAtomically` reversal; POS screen rendering; Retailer dashboard hides Promote CTA; Wholesaler dashboard shows Promote CTA & enquiries; Customer Insights access-denied state + Request Access action; Owner Control Center fail-closed deny for non-admin & authorized access for owner. |
| `AdaptiveTabletRobolectricTest` | 2 | 2 | 0 | 0 | 3.606s | Expanded `900dp x 1000dp` 2-pane POS side-by-side catalog + cart rendering; Urdu RTL (`LayoutDirection.Rtl`) POS verification. |
| `ExampleRobolectricTest` | 1 | 1 | 0 | 0 | 0.041s | Baseline Compose/Android application context check. |
| `ExampleUnitTest` | 1 | 1 | 0 | 0 | 0.001s | Baseline JVM sanity check. |
| `Phase3PerformanceBenchmarkTest` *(Phase 3 addition)* | 6 | 6 | 0 | 0 | 11.350s | Bounded parallel 3.83x speedup, SWR non-blocking dashboard under 1500ms secondary delay, partial-failure banner resilience, Owner lazy tab deferral, 5-way single-flight sync dedup, 500-item Room + analytics benchmark. |
| **TOTAL** | **26** | **26** | **0** | **0** | **16.707s** | **100% PASS** |

---

## 3. Firestore Rules Emulator Test Results (`firestore.test.js`)

Command: `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`

| Test Name | Status | Duration |
|---|---|---|
| `Unauthenticated users are denied across all collections` | **PASS** | 962.3 ms |
| `User profile creation & cross-user isolation` | **PASS** | 324.1 ms |
| `Email spoofing & privilege escalation to Admin / Entitlements are blocked` | **PASS** | 303.1 ms |
| `Business creation, Wholesaler pending approval & rating isolation` | **PASS** | 369.7 ms |
| `POS sales, ledger entries & financial immutability + client queries` | **PASS** | 219.9 ms |
| `Promotions & Announcements enforce owner verification and 3-day expiry limit` | **PASS** | 252.1 ms |
| **Total Rules Suite** | **6 / 6 PASS** | **3309.2 ms** |

---

## 4. Build & Static Analysis Verification

- **`compile_applet`:** **PASS** (`Build succeeded - the applet is compiled`).
- **`./gradlew assembleDebug`:** **PASS** (`app/build/outputs/apk/debug/app-debug.apk`, exact size: **`30,332,413` bytes**).
- **`./gradlew :app:lintDebug`:** **PASS** (`app/build/reports/lint-results-debug.xml`: **0 Errors**, **0 Fatal**, **59 non-fatal Warnings**; Android `AutoMirrored` deprecation warnings remediated).
- **Live Firebase Rules Deployment:** **PASS** (`firestore.rules` deployed to project `gen-lang-client-0970634676` / DB `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`).

---

## 5. Architecture & Boundary Audit Checklist

- [x] Domain rules have zero Android UI (`androidx.compose`) imports — **PASS**.
- [x] Every ViewModel consumes repository interfaces rather than raw DAOs/SDKs directly (except `AiAdvisorViewModel` -> `FirebaseAiAdvisorRepository`) — **PASS**.
- [x] No hardcoded financial analytics or fake mock transaction datasets in production flows — **PASS**.
- [x] Room + Firestore preserve immutable ledger/movement/expense/sale totals — **PASS**.
- [ ] Live OAuth Credential Manager Google Sign-In & Gemini AI live network round-trip on physical Android device — **NOT VERIFIED (No ADB/physical device in container; requires device QA)**.
