# KAROBAR MANAGER — PHASE 8 WHOLESALER GATES VERIFICATION REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Audit Date:** 2026-12-18  

---

## 1. Six Independent Wholesaler Access Gates

Wholesaler access to marketplace publishing & quotes (`WHOLESALER_MARKETPLACE`, `WHOLESALER_QUOTES`) requires **all six** independent conditions to be satisfied simultaneously in `FeatureAccessPolicy.evaluate(...)` (`BusinessRules.kt`), Cloud Functions (`evaluateFeatureAccess` in `functions/index.js`), and Owner Inspector UI (`OwnerProfileDirectoryTab.kt`) + User Profile UI (`MyProfileAndVerificationScreen`):

| Gate # | Independent Condition | Blocking Reason Code When Failed | Verification Evidence | Status |
|---|---|---|---|---|
| 1 | **Account Registration / Approval** (`status == APPROVED`; not `PENDING_APPROVAL` or `SUSPENDED`) | `WHOLESALER_APPROVAL_PENDING` / `ACCOUNT_SUSPENDED` | `Phase7IdentityAndGovernanceVerificationTest` #3 (Gate 2 & 7); `Phase8GovernanceAndIntegrityTest` #1 | PASS |
| 2 | **Permanent Identity Verification** (`verificationStatus == VERIFIED` when `wholesalerRequireVerification = true`) | `VERIFICATION_PENDING` | `Phase7IdentityAndGovernanceVerificationTest` #3 (Gate 1); `MyProfileAndVerificationScreen` | PASS |
| 3 | **Platform Monthly Fee Assessment** (`monthlySubscriptionFeePaisa` from `PlatformSettings`) | Assessment shown in UI (`owner_wholesaler_six_status_summary`, `wholesaler_six_status_card`) | `Phase7IdentityAndGovernanceVerificationTest` #4; `Phase7LenovoTabletVerificationTest` | PASS |
| 4 | **Fee Payment Period Active** (`subscriptionStatus == ACTIVE` and `nowMs < subscriptionExpiresAtEpochMs`, strict `<` boundary) | `WHOLESALER_FEE_REQUIRED` / `WHOLESALER_FEE_EXPIRED` | `Phase7IdentityAndGovernanceVerificationTest` #3 (Gate 3, 4, 5); `Phase8GovernanceAndIntegrityTest` #2 | PASS |
| 5 | **Owner Manual Payment Receipt Verification** (`wholesalerPayments` immutable receipt record; zero auto-billing) | Displayed in Inspector & Profile (`VERIFIED BY OWNER` / receipt ref); enforced via rules (`admins` write-only `wholesalerPayments`) | `Phase7IdentityAndGovernanceVerificationTest` #4; `Phase7LenovoTabletVerificationTest`; `firestore.test.js` #13; `functions/index.test.js` #7 | PASS |
| 6 | **Granular Feature Entitlement Check** (`entitlements/{featureKey}` not revoked and not expired at `nowMs >= expiresAtEpochMs`) | `EXPLICITLY_LOCKED` / `ENTITLEMENT_EXPIRED` | `Phase7IdentityAndGovernanceVerificationTest` #3 (Gate 6); `functions/index.test.js` #7 | PASS |

---

## 2. Live Runtime Note

Emulator security rules (`firestore.test.js` 14/14 PASS), Cloud Functions domain logic (`functions/index.test.js` 8/8 PASS), and JVM/Robolectric UI & domain tests (`Phase7IdentityAndGovernanceVerificationTest`, `Phase7LenovoTabletVerificationTest`, `Phase8GovernanceAndIntegrityTest`) all pass. Live device end-to-end execution against `gen-lang-client-0970634676` remains **NOT RUN / BLOCKED** without Firebase deployment and attached hardware.
