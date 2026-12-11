# Changelog

All notable changes to Quicky are documented in this file.

## [0.1.1] - 2026-12-11

### Added
- New Apple-inspired adaptive launcher icon and in-app header logo
- History modal bottom sheet from the top bar to declutter the main screen
- SHA-256 checksum verification for OTA updates against `SHA256SUMS.txt`

### Fixed
- Download failures when switching between two Wi-Fi networks or between Wi-Fi and mobile data
- OTA update check GitHub repository slug and release APK asset selection

### Improved
- Fresh UI redesigned with Apple HIG grouped surfaces and Appllama design tokens
- Stabilized download speed, ETA, and sparkline telemetry with time-normalized EWMA smoothing
- Clear, everyday terminology across all screens and connection status pills

## [0.1.0] - 2026-12-11

### Added
- Initial multi-interface download engine (Wi-Fi + Mobile Data + Dual-STA 2nd Wi-Fi + Ethernet)
- Foreground service with Live Updates progress notification and OTA updater
