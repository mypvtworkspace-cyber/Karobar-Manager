# KAROBAR MANAGER — PHASE 8 KMR/KMW IDENTITY INTEGRITY REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Audit Date:** 2026-12-18  

---

## 1. Identity Contract Verification

| Rule | Implementation Evidence | Test Evidence | Status |
|---|---|---|---|
| **Retailer Permanent ID** (`KMR-XXXXX`) | `ProfileIdFormat.format(BusinessType.RETAILER, seq)` -> `KMR-00001` .. `KMR-99999+`; client fallback and Cloud Function `allocateProfileIdAndProvisionProfile` | `Phase6KmrKmwIntegrationTest`, `Phase7IdentityAndGovernanceVerificationTest`, `functions/index.test.js` #6 | PASS |
| **Wholesaler Permanent ID** (`KMW-XXXXX`) | `ProfileIdFormat.format(BusinessType.WHOLESALER, seq)` -> `KMW-00001` .. `KMW-99999+`; independent counter document | `Phase6KmrKmwIntegrationTest`, `Phase7IdentityAndGovernanceVerificationTest`, `functions/index.test.js` #6 | PASS |
| **Firebase Auth UID Separation** | Auth `uid` stored in `ownerUid` / `users/{uid}`; `profileId` stored separately on `businesses/{bizId}` and indexed in `profileIdIndex/{profileId}` | `Phase7IdentityAndGovernanceVerificationTest` #1, `firestore.test.js` #13/#14 | PASS |
| **Idempotency & Concurrency Uniqueness** | Firestore transaction on `profileIdCounters` + `profileIdIndex/{profileId}` prevents duplicate allocation under concurrent requests & recovers existing profile on retry | `functions/index.test.js` #6, `firestore.test.js` #13/#14 | PASS |
| **Immutability After Assignment** | `firestore.rules` rejects client updates that mutate non-blank `profileId`, `ownerUid`, `businessType`, or self-set `verificationStatus` / `ownerFeaturesUnlocked` | `firestore.test.js` #13 (`assertFails` on tamper attempts) | PASS |
| **Room v4 Case-Insensitive Search & Sync Order** | `KarobarDao.getBusinessByProfileId` (case-insensitive, blank excluded) & outbox ordering (`USER_PROFILE` -> `BUSINESS` -> dependent ops) | `Phase7IdentityAndGovernanceVerificationTest` #2 (`Phase6KmrKmwIntegrationTest` v3->v4 migration) | PASS |
| **No Paid Subscription for Retailers** | Retailers only require Owner verification when `retailerRequireVerification = true`; zero recurring fee checks apply to `BusinessType.RETAILER` | `Phase8GovernanceAndIntegrityTest` #2, `Phase6KmrKmwIntegrationTest` #2 | PASS |

---

## 2. Live Production Caveat

Live concurrent multi-device KMR/KMW allocation and Firestore `profileIdIndex` stress verification against production `gen-lang-client-0970634676` are **NOT RUN / BLOCKED** awaiting Firebase CLI authentication and physical test devices.
