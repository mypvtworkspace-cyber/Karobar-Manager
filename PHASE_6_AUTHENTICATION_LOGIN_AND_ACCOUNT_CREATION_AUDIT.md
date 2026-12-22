# PHASE 6 — AUTHENTICATION, LOGIN & ACCOUNT CREATION AUDIT

**Application:** Karobar Manager  
**Scope:** Elimination of unprovisioned/placeholder auth patterns, Google Sign-In (`CredentialManager`) Login vs Create Account separation, Owner Admin dual-email bootstrap, and session sign-out hygiene.

---

## 1. Authentication Security Compliance Check
- **Mandatory Codebase Scan:**
  - Command: `grep -rI -E "signInAnonymously|signInWithEmailAndPassword|\.apps\.googleusercontent\.com" app/src/main`
  - Result: **`CLEAN_ZERO_MATCHES`** (0 occurrences across `app/src/main`).
- All Google Sign-In authentication uses Android Jetpack `CredentialManager` (`GetSignInWithGoogleOption` for explicit button flows and `GetGoogleIdOption` with `setAutoSelectEnabled(true)` for silent returning-session restore), retrieving `R.string.default_web_client_id` generated from `app/google-services.json`.

## 2. Login vs Create Account Separation (`GoogleSignInHelper.kt` & `AppShell.kt`)
- **Explicit Mode Options on `AuthScreen`:**
  - **Login with Google (`google_sign_in_button`):** Intended for returning shopkeepers and Owner Admins (`mypvtworkspace@gmail.com`, `zk0967518@gmail.com`); authenticates via `CredentialManager` + Firebase Auth and loads existing `user_profiles`, `businesses`, and `KMR-`/`KMW-` identity.
  - **Create Account with Google (`google_create_account_button`):** Authenticates via Google `CredentialManager` and routes new accounts cleanly into `WelcomeOnboardingScreen` where business creation allocates their permanent `KMR-` (Retailer) or `KMW-` (Wholesaler) profile ID.
- Cancellation (`GetCredentialCancellationException`) resets loading spinners gracefully without false failure errors or dead-end spinners.
- **Sign Out (`signOut`):** Uses `NonCancellable` coroutine context to clear `CredentialManager` credential state before calling `Firebase.auth.signOut()`, preventing stale auto-relogin loops.

## 3. Owner Admin Bootstrap & Authorization
- Configured Owner Admin bootstrap emails: `mypvtworkspace@gmail.com` and `zk0967518@gmail.com`.
- `BusinessFirestoreRepository.ensureUserProfileAndAdminBootstrap(...)` preserves/caches user identity in `users/{uid}` and Room `user_profiles`, while server rules (`firestore.rules`) and `OwnerAccessState` (`Loading`, `Authorized`, `AccessDenied`, `ErrorWithRetry`) enforce fail-closed owner authorization.

## 4. Verification Evidence
- Static scan across `app/src/main`: **0 violations**.
- `Phase6KmrKmwIntegrationTest`: `auth screen renders skip intro and separate login vs create account google buttons` **PASSED**.
- `Phase5EndToEndWorkflowRobolectricTest`: verified `OwnerAccessState` gating (`Loading`, `ErrorWithRetry`, `AccessDenied`, `Authorized`) **PASSED**.
- `firestore.test.js`: Test 11 verified dual-admin bootstrap, custom claim checks, and revocation rules against the Firestore Emulator (**PASSED**).

## 6. External Device Blocker
- Interactive Google One Tap / Credential Manager account-chooser sheets depend on Google Play Services and valid OAuth SHA-1/SHA-256 fingerprints on a physical device or Google-Play emulator image. Local unit tests verified UI rendering, cancellation/state wiring, and zero prohibited auth APIs; live device OAuth sign-in remains pending physical APK installation.
