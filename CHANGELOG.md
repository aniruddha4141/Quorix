# Changelog

All notable changes to **Quorix** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.5.2] - 2026-12-01

### Security & Stability (71 Bug Fixes)
- **Windows Hello & Cryptography**: Fail-closed `WindowsHelloService` verification when `UserConsentVerifier` is unavailable or throws, concurrent stdout/stderr draining with real process timeouts, `DestroyableAesKey` wrapping so `VaultSession.lock()` / `unlock()` / `updateKey()` explicitly zero AES key bytes in memory, `split(":", -1)` ciphertext validation, and temporary buffer zeroing in `TotpService` / `PasswordGeneratorService`.
- **2FA, CSV, Backup & Update Services**: Varint bounds and wire-type validation in Google Authenticator migration decoding, CSV-vs-URI routing fix, literal `+` preservation in `otpauth://` paths, Aegis/2FAS validation, intra-import/backup deduplication, standalone `totp_entries` backup & restore (`BackupPayload.BackupTotpEntry`), KDF algorithm & iteration cap checks, `FaviconService` async HTTP & failed-lookup eviction, and SemVer pre-release/build comparison (`BigInteger`) in `UpdateCheckService`.
- **Database & Vault Services**: Connection cleanup on PRAGMA failure + `PRAGMA busy_timeout = 5000`, `totp_entries` & vault-settings cleanup on `resetVault()`, default category rename protection, `SecurityAuditService` health score calculation over active credentials, `CategoryAutoClassifier` priority domain rules (`aws.amazon` before `amazon`) and uniform word boundaries, FX-thread marshaling in `ClipboardService`, and defensive copies + lock-free listener notifications in `SettingsService`.
- **UI, Profiles & Installer**: Deferred `profiles.json` persistence in `WelcomeSetupController` (`prepareNewProfile`), `NavigationManager` listener detachment on profile switch, `AllPasswords` grid `ColumnConstraints`, `PasswordDetails` long-username/password wrapping and `Timeline` detach cleanup, `SecurityAudit` multi-issue checkbox sync, `Categories` button click bubbling fix, `.search-box-focused` / `.input-group-focused` focus-ring wiring across all views, and `SetupProgram.cs` `Uninstall.cmd` quoting & Zip Slip trailing-separator hardening.

---

## [2.5.1] - 2026-12-01

### Added
- **Dedicated `2FA Authenticator` Section**: New sidebar section displaying standalone 2FA keys and credential-linked TOTP codes in one live grid with 30-second countdown rings, instant copy, and add/edit/delete management.
- **2FA Key & Direct QR Code Importer**: Import 2FA secrets directly from **QR code images/screenshots** (`.png`, `.jpg`, or **Paste QR from Clipboard** via `Win+Shift+S` — offline ZXing decoder), **Google Authenticator** (`otpauth-migration://offline?data=...` protobuf decoder), **`otpauth://totp/...` URI lists** (Ente Auth, Proton Pass, KeePassXC, 1Password), **Aegis JSON**, **2FAS JSON**, and generic **CSV/JSON** exports.
- **Expanded Password CSV Importer**: Import passwords from **Google Passwords**, **Chrome**, **Edge**, **Firefox**, **Bitwarden**, **1Password**, **LastPass**, **Dashlane**, **Proton Pass**, **Apple Passwords**, and **KeePassXC** CSV exports.
- **Auto-Sort Categories (`CategoryAutoClassifier`)**: 100% offline domain and Android package classifier with one-click **Auto-Sort Passwords** in **Categories** and **All Passwords** (sort `"Other"` only or re-sort all) plus automatic categorization on CSV import.
- **Skip Audit Controls**: Skip individual passwords, select multiple passwords with checkboxes (`Skip Selected`), or `Skip All` to clear all audit alerts across Security Audit, Dashboard, sidebar badges, and Notifications (with one-click restore anytime).
- **Website Logo & Favicon Loading**: Asynchronously fetches and caches website favicons for Passwords and 2FA Authenticator entries when online, with clean monogram fallback when offline (stripping `www.` prefixes so `www.boot.dev` shows `BO` instead of `WW`).

### Improved & Fixed
- **All Passwords Performance & Column Alignment**: Cached vault decryption per view and added incremental batch rendering (`40` rows / `30` grid cards + auto-load on scroll) so opening and filtering large vaults is instantaneous, and unified header/row column widths (`Website`, `Username`, `Password`, `Category`, `Updated`, `Actions`).
- **Responsive Window Sizing & Long-URL Handling**: Clamped default and minimum window dimensions to screen visual bounds so Quorix fits cleanly on laptop/1080p screens, capped long URLs in Credential Details with ellipsis + hover tooltip so category and strength badges never collapse into `...`, and fixed the 2FA countdown ring clipping against the seconds label.

---

## [2.5.0] - 2026-11-30

### Added
- **Windows Hello / DPAPI Quick Unlock**: Wrap the vault DEK with Windows DPAPI + Windows Hello (`UserConsentVerifier`) for biometric or PIN unlock while keeping your Master Password as recovery key.
- **Multi-User Vault Profiles**: Name-based onboarding and profile switcher (`profiles.json`) supporting isolated encrypted vaults per user.
- **Per-Credential TOTP 2FA**: Store encrypted TOTP secrets per credential with live 6-digit codes and countdown rings in Credential Details.
- **GitHub Release Update Notifier**: Automatic version check against GitHub Releases in Settings and startup.

### Fixed
- Fixed Dashboard quick-action buttons and layout responsiveness.

---

## [2.4.0] - 2026-11-29

### Added
- Complete native Java 21 + JavaFX desktop implementation (`QuorixApplication`, `QuorixLauncher`) following the Google Stitch specifications.
- **Cryptographic Engine**: AES-256-GCM authenticated encryption, PBKDF2-HMAC-SHA256 (310,000 iterations), KEK-wrapped 256-bit DEK, `SecureRandom` nonces/salts, and versioned `v1` ciphertext format.
- **SQLite Vault Storage**: Automatic schema initialization (`schema_version`, `vault_config`, `categories`, `credentials`, `app_settings`) with encrypted-at-rest credential fields.
- **All 12 Primary Screens**: Welcome & Setup Wizard, Unlock/Lock Vault, Dashboard, All Passwords, Favorites, Categories, Add/Edit Password, Password Details, Password Generator, Security Audit, Settings, and Backup & Restore.
- **All 4 Themes**: `Quorix Dark (Default)`, `Daylight Porcelain`, `Emerald Cipher`, and `Nordic Frost` with live runtime switching and SQLite persistence.
- **Encrypted Backup & Restore**: Versioned `.quorixvault` archives with password verification, integrity validation, and `MERGE` / `REPLACE` restore modes.
- **Automated Test Suite**: Unit, database integration, security audit, backup/restore, theme persistence, and JavaFX FXML/CSS smoke tests (`13` tests).
- **GitHub Repository Structure**: Root Maven layout, GitHub Actions CI workflow, issue/PR templates, and full documentation suite.
