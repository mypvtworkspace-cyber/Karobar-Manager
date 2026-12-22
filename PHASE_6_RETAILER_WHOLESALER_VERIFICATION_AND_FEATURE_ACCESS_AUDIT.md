# PHASE 6 — RETAILER & WHOLESALER VERIFICATION AND FEATURE ACCESS AUDIT

**Application:** Karobar Manager  
**Scope:** Separation of business profile creation from feature activation, `FeatureAccessPolicy`, `FeatureAccessGateDialog`, `MyProfileAndVerificationScreen`, Play-compliant Photo Picker evidence attachment, and live unlock propagation.

---

## 1. Profile Creation vs Feature Activation Separation
- Creating a Retailer (`KMR-XXXXX`) or Wholesaler (`KMW-XXXXX`) account immediately sets:
  - `verificationStatus = VerificationStatus.PENDING`
  - `ownerFeaturesUnlocked = false`
- Under default `PlatformSettings` (`retailerRequireVerification = true`, `wholesalerRequireVerification = true`), creating a profile **grants access to Profile Identity & Verification (`View My Profile`)** while locking operational features (`POS_BILLING`, `INVENTORY`, `LEDGER`, `CUSTOMER_INSIGHTS`, `WHOLESALER_MARKETPLACE`, `WHOLESALER_QUOTES`, `AI_BUSINESS_ADVISOR`, `SPONSORSHIP_ADS`) until verified or explicitly unlocked by the Platform Owner.

## 2. Deterministic Evaluation Order (`FeatureAccessPolicy.evaluate`)
Implemented in `/app/src/main/java/com/example/domain/rules/BusinessRules.kt`:
1. `isOwnerAdmin == true` -> **ALLOWED** (`OWNER_ADMIN`)
2. `business == null` -> **DENIED** (`NO_BUSINESS_PROFILE`)
3. `status in [SUSPENDED, BLOCKED]` -> **DENIED** (`ACCOUNT_SUSPENDED`, includes audit reason)
4. Explicit `FeatureEntitlementItem` for `featureKey`:
   - `enabled == false` -> **DENIED** (`EXPLICITLY_LOCKED`)
   - `expiresAtEpochMs > 0 && nowMs >= expiresAtEpochMs` -> **DENIED** (`ENTITLEMENT_EXPIRED`)
   - Otherwise -> **ALLOWED** (`EXPLICIT_ENTITLEMENT`)
5. `featureKey == "customer_insights"` with `customerInsightsGateEnabled == true` -> **DENIED** (`OWNER_APPROVAL_REQUIRED`)
6. Pending verification check (`requiresVerification && verificationStatus != VERIFIED && !ownerFeaturesUnlocked`) -> **DENIED** (`VERIFICATION_PENDING`)
7. Wholesaler-specific controls:
   - `status == PENDING_APPROVAL` -> **DENIED** (`WHOLESALER_APPROVAL_PENDING`)
   - Paid tier keys (`wholesaler_quotes`, `sponsorship_ads`, `wholesaler_marketplace`): checks `SubscriptionStatus.EXPIRED` or `nowMs >= subscriptionExpiresAtEpochMs` (`WHOLESALER_FEE_EXPIRED`) and `SubscriptionStatus.NONE` without override (`WHOLESALER_FEE_REQUIRED`).
8. Verified & Active -> **ALLOWED** (`VERIFIED_AND_ACTIVE`).

Every denial returns **both English and Urdu** messages (`reasonMessageEn`, `reasonMessageUr`) localized dynamically via `preferences.languageCode`.

## 3. UI Surfaces & Gate Flows
- **My Profile & Verification (`MyProfileAndVerificationScreen.kt`):**
  - Displays `profileId` (`KMR-`/`KMW-` or `"Pending Server Allocation"`), Clipboard Copy button, Auth UID, owner email, created timestamp, wholesaler fee status, and clickable `FeatureKey` permission matrix.
  - Uses Android Photo Picker (`ActivityResultContracts.PickVisualMedia(ImageOnly)`) for zero-permission verification evidence attachment (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` omitted for Play Policy compliance).
- **Locked Feature Dialog (`FeatureAccessGateDialog` in `KarobarComponents.kt`):**
  - Displays feature name, user's `profileId`, bilingual denial reason, optional Owner note field, **View My Profile** CTA, and **Contact Owner** CTA (persists `SupportTicketItem` with `profileId`, `ownerUid`, `businessId`, `accountType`, `featureKey`, plus optional WhatsApp/Email/Call intents when configured).
- **Enforced Entrypoints:** `AppShell.kt`, `BusinessDashboardScreen.kt`, `WholesalerDashboardScreen.kt`, `MoreHubSettingsScreen.kt`, `CustomerInsightsScreen.kt`, `WholesalerMarketplaceScreens.kt`, `AiBusinessAdvisorScreen.kt`.

## 4. Verification Evidence
- `Phase6KmrKmwIntegrationTest`: Verified `FeatureAccessPolicy` across `VERIFICATION_PENDING`, timed `EXPLICIT_ENTITLEMENT`, exact expiry boundary (`nowMs >= expiresAtEpochMs` -> `ENTITLEMENT_EXPIRED`), `WHOLESALER_FEE_EXPIRED`, `ACCOUNT_SUSPENDED`, bilingual strings, `MyProfileAndVerificationScreen`, `FeatureAccessGateDialog` ticket submission, and `MainSessionViewModel` reactive unlock after Owner review (`8/8 PASS`).
- `functions/index.test.js`: Verified backend scheduled/callable expiry check logic (`8/8 PASS`).

## 5. External Verification Needed
- End-to-end Firebase Cloud Messaging push delivery on Owner approval requires a physical/Play Services device with valid FCM registration token.
