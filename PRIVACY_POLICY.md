# Privacy Policy — Quicky

**Effective Date:** December 11, 2026

Quicky is an open-source, local-first Android download manager. Your privacy is built into its architecture:

## 1. Data We Do Not Collect
- Quicky has **no backend servers**, **no analytics**, **no crash telemetry SDKs**, and **no advertising**.
- We do not collect, transmit, or sell your personal information, device identifiers, browsing history, or downloaded URLs.

## 2. Network Requests
- Quicky only connects directly to the download URLs you explicitly paste, type, or share into the app.
- When multi-interface bonding is enabled, requests are routed directly from your device's active interfaces (Wi-Fi, Cellular, Ethernet, or Secondary Wi-Fi) to the host of the URL you provided.

## 3. Local Storage & Permissions
- **Download History & Resume Metadata:** Stored exclusively on your device (`quicky_history.json` and `*.quicky.json`) and excluded from ADB cloud backups (`android:allowBackup="false"`).
- **Downloads:** Saved to your device's `Downloads/Quicky` folder via Android `MediaStore`.
- **Location Permission (`ACCESS_FINE_LOCATION`):** Requested only when you open the **Secondary Wi-Fi (Dual-STA)** scanner, as required by Android to read nearby Wi-Fi SSIDs. Quicky never stores or transmits location coordinates.
- **Notifications (`POST_NOTIFICATIONS`):** Used solely for foreground download progress and shade controls (`Pause`, `Resume`, `Cancel`).

## 4. Contact
For privacy questions, open an issue in the project's GitHub repository.
