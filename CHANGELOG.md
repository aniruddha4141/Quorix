# Changelog

All notable changes to **Quorix** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
