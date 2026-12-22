# KAROBAR MANAGER — PHASE 8 LENOVO TB330FU TABLET QA REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Reference Tablet Target:** **Lenovo TB330FU** (Adaptive tablet layout with zero device-specific hardcoding)  
**Audit Date:** 2026-12-18  

---

## 1. Device Connectivity Verification

| Check | Command | Output | Status |
|---|---|---|---|
| ADB device probe | `adb devices -l` | `List of devices attached` (0 devices; no Lenovo TB330FU attached) | **BLOCKED (No Hardware)** |

---

## 2. Physical Lenovo TB330FU QA Status

**PHYSICAL LENOVO TB330FU QA: BLOCKED / NOT RUN**  
No physical Lenovo TB330FU tablet is connected in the container; therefore physical portrait/landscape rotation, multi-window resizing, real touch/stylus/keyboard ergonomics, hardware display density rendering, and on-device cold startup cannot be certified in this environment.

---

## 3. Adaptive Tablet Robolectric Verification (JVM Geometry Simulation Only)

Code-level and Robolectric tablet-geometry tests (`w1200dp-h750dp-mdpi` / expanded width >= 840dp) verified **3/3 PASS**:
- **`AdaptiveTabletRobolectricTest` (2/2 PASS):** Verified `NavigationRail` visibility and expanded tablet layout behavior without stretched smartphone UI.
- **`Phase7LenovoTabletVerificationTest` (1/1 PASS):** Verified simultaneous two-pane List-Detail rendering (`owner_profile_results_list` alongside `owner_profile_inspector_pane`) and full 6-status wholesaler fee verification summary on `1200dp x 750dp` width.
- **No Device Hardcoding Check:** Searched layout code (`BoxWithConstraints`, `maxWidth >= 840.dp`, WindowSizeClass-driven adaptive branching); no `TB330FU` model checks exist in production source.

---

## 4. Operator Physical Lenovo TB330FU Checklist

1. Connect Lenovo TB330FU via USB/Wireless ADB and confirm `adb -s <serial> shell getprop ro.product.model` reports `TB330FU`.
2. Install build and verify both landscape (`NavigationRail` + two-pane Owner Profile Inspector + POS split layout) and portrait orientations, plus split-screen resizing, offline sync, and Owner Governance confirmation modals.
