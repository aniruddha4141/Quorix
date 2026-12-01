<div align="center">

# Quorix – Desktop Password Manager

**Offline-first, zero-knowledge desktop password manager built with Java 21, JavaFX, FXML, JavaFX CSS, and SQLite.**

[![Java](https://img.shields.io/badge/Java-21%20LTS-ED8B00?logo=openjdk&logoColor=white)](https://adoptium.net/)
[![JavaFX](https://img.shields.io/badge/JavaFX-21.0.5-007396?logo=java&logoColor=white)](https://openjfx.io/)
[![SQLite](https://img.shields.io/badge/SQLite-JDBC%203.47-003B57?logo=sqlite&logoColor=white)](https://www.sqlite.org/)
[![Encryption](https://img.shields.io/badge/Encryption-AES--256--GCM%20%7C%20PBKDF2-603CE2)](SECURITY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-4ADE80.svg)](LICENSE)

</div>

<br/>

<div align="center">
  <img src="docs/images/dashboard-dark.png" alt="Quorix Vault Overview – Quorix Dark Theme" width="900" />
</div>

---

## Overview

**Quorix** is a native JavaFX desktop password manager designed for local cryptographic privacy, zero cloud telemetry, and daily speed. All sensitive credential data is encrypted on-device with **AES-256-GCM** using keys derived via **PBKDF2-HMAC-SHA256** before touching `quorix.db`.

Its UI is built from the Quorix design system in native JavaFX layouts, FXML templates, vector `SVGPath` icons, bundled `Inter` and `JetBrains Mono` typography, and four dynamically switchable CSS themes.

---

## Features

- **Welcome & Setup Wizard**: 3-step vault creation with owner name, Master Password strength & entropy meter, optional hint, zero-knowledge acknowledgement, and initial security preferences.
- **Lock & Unlock Vault**: Authenticated unlock with **Windows Hello / DPAPI Quick Unlock**, multi-user vault profile switcher, password visibility toggle, locked item counter, password hint modal, vault reset option, and automatic inactivity/minimize locking.
- **Dashboard**: Real-time SQLite-backed KPIs (total accounts, favorites, weak passwords, reused passwords), Security Health Score banner, and recently accessed / recently added lists with website favicons.
- **All Passwords**: Fast cached search (`Ctrl+K`), incremental batch rendering for large vaults, category filter pills, sorting (`Recently updated`, `Name A–Z`, `Security status`), List & Grid views, one-click **Auto-Sort**, favorite pinning, copy, inspect, edit, and delete confirmation.
- **2FA Authenticator**: Dedicated live TOTP code workspace with 30-second countdown rings, instant copy, add/edit/delete management, and **Direct QR Code Importer** (`.png`/`.jpg` or clipboard screenshot paste), **Google Authenticator** (`otpauth-migration://`), **`otpauth://totp/...`**, **Aegis**, **2FAS**, and **CSV/JSON** import.
- **Favorites**: Dedicated 3-column action card view with strength indicators and one-click copy.
- **Categories**: 7 default categories (`Work`, `Banking`, `Email`, `Social Media`, `Shopping`, `Entertainment`, `Other`), offline **Auto-Sort Passwords** classifier, plus custom folder creation, renaming, and safe deletion with automatic reassignment.
- **Add / Edit Password**: Encrypted fields, optional encrypted TOTP 2FA secret, visibility toggle, inline `SecureRandom` password generator, live strength bar, and validation.
- **Password Details**: Masked/revealed password display, live TOTP 2FA code & countdown ring, copy username, copy password with auto-clear clipboard timer, notes, and timestamps.
- **Password Generator**: `SecureRandom`-backed generator (8–64 characters), uppercase/lowercase/numbers/symbols toggles, ambiguous character exclusion (`0, O, I, l, 1`), live entropy bits, and direct credential creation.
- **Security Audit**: 100% local scan flagging weak passwords, reused passwords, and duplicate domain/username entries with direct remediation and **Skip Audit** controls (individual, multi-select, or Skip All).
- **Settings**: Instant runtime switching across all **4 themes**, Windows Hello Quick Unlock, auto-lock timeout, clipboard auto-clear timer, lock-on-minimize toggle, Master Password change (atomic DEK re-wrapping), GitHub Release update notifier, and application diagnostics.
- **Backup & Restore**: Export and import versioned `.quorixvault` archives sealed with AES-256-GCM (`Merge` / `Replace` restore modes), plus CSV import from **Google Passwords**, **Chrome**, **Edge**, **Firefox**, **Bitwarden**, **1Password**, **LastPass**, **Dashlane**, **Proton Pass**, **Apple Passwords**, and **KeePassXC** with automatic category detection.

---

## Screenshots

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/all-passwords.png" alt="All Passwords" width="100%" /><br/>
      <sub><b>All Passwords</b> — Search, category filters, website logos, sorting &amp; quick actions</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/authenticator-2fa.png" alt="2FA Authenticator" width="100%" /><br/>
      <sub><b>2FA Authenticator</b> — Live TOTP codes, countdown rings &amp; QR/app importer</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/password-generator.png" alt="Password Generator" width="100%" /><br/>
      <sub><b>Password Generator</b> — <code>SecureRandom</code> generator &amp; live entropy meter</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/security-audit.png" alt="Security Audit" width="100%" /><br/>
      <sub><b>Security Audit</b> — Weak/reused detection &amp; Skip Audit controls</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/backup-restore.png" alt="Backup and Restore" width="100%" /><br/>
      <sub><b>Backup &amp; Restore</b> — Encrypted <code>.quorixvault</code> &amp; CSV imports</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/settings-themes.png" alt="Settings and Themes" width="100%" /><br/>
      <sub><b>Settings</b> — Live theme switcher, Windows Hello &amp; security controls</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/unlock-vault.png" alt="Unlock Vault" width="100%" /><br/>
      <sub><b>Vault Lock Screen</b> — AES-256-GCM unlock with Windows Hello &amp; profile switcher</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/setup-installer.png" alt="Windows Installer" width="100%" /><br/>
      <sub><b>Windows Installer</b> — Quorix-themed <code>Setup.exe</code> wizard</sub>
    </td>
  </tr>
</table>

---

## Themes

Quorix ships with all four themes, switchable live from **Settings → Appearance** and persisted in SQLite:

| Theme | Style | Background | Primary | Primary Container |
| :--- | :--- | :--- | :--- | :--- |
| **Quorix Dark (Default)** | Deep obsidian-navy | `#0B0E17` | `#CABEFF` | `#603CE2` |
| **Daylight Porcelain** | Crisp light mode | `#F8F9FF` | `#1E30B2` | `#3B4CCA` |
| **Emerald Cipher** | Dark pine-charcoal | `#0B1612` | `#68DBA9` | `#006C4A` |
| **Nordic Frost** | Arctic fjord-slate | `#0E141C` | `#93CCFF` | `#006398` |

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/dashboard-dark.png" alt="Quorix Dark Theme" width="100%" /><br/>
      <sub><b>Quorix Dark (Default)</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/theme-daylight-porcelain.png" alt="Daylight Porcelain Theme" width="100%" /><br/>
      <sub><b>Daylight Porcelain</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/theme-emerald-cipher.png" alt="Emerald Cipher Theme" width="100%" /><br/>
      <sub><b>Emerald Cipher</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/theme-nordic-frost.png" alt="Nordic Frost Theme" width="100%" /><br/>
      <sub><b>Nordic Frost</b></sub>
    </td>
  </tr>
</table>

---

## Quick Start

### Prerequisites
- **Java 21 JDK**
- **Apache Maven 3.9+**

### Run Tests
```bash
mvn test
```

### Run Desktop Application
```bash
mvn javafx:run
```

### Build & Run Shaded JAR
```bash
mvn clean package
java -jar target/quorix-2.5.1.jar
```
On Windows, you can also run [`run-quorix.bat`](run-quorix.bat).  
To override the SQLite database location (defaults to `%USERPROFILE%\.quorix\quorix.db`):
```bash
java -Dquorix.db.path=./quorix.db -jar target/quorix-2.5.1.jar
```

---

## Repository Structure

```text
.
├── .github/
│   ├── ISSUE_TEMPLATE/             # Bug, feature, and security issue templates
│   ├── workflows/ci.yml            # GitHub Actions build & test pipeline
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/
│   ├── images/                     # Application & theme screenshots
│   ├── ARCHITECTURE.md             # System, database, and cryptographic architecture
│   ├── DESIGN_REFERENCE.md         # Screen, layout, and theme token specification
│   └── WINDOWS_PACKAGING.md        # Windows .exe / Setup.exe packaging guide
├── src/
│   ├── main/
│   │   ├── java/com/quorix/passwordmanager/
│   │   │   ├── QuorixApplication.java
│   │   │   ├── QuorixLauncher.java
│   │   │   ├── configuration/
│   │   │   ├── controllers/
│   │   │   ├── database/
│   │   │   ├── models/
│   │   │   ├── navigation/
│   │   │   ├── repositories/
│   │   │   ├── security/
│   │   │   ├── services/
│   │   │   └── utilities/
│   │   └── resources/
│   │       ├── css/                # base.css + 4 theme stylesheets
│   │       ├── fonts/              # Inter.ttf, JetBrainsMono.ttf
│   │       └── views/              # 13 FXML templates
│   └── test/java/com/quorix/passwordmanager/
├── pom.xml
├── run-quorix.bat
├── CHANGELOG.md
├── CODE_OF_CONDUCT.md
├── CONTRIBUTING.md
├── LICENSE
├── README.md
├── SECURITY.md
└── TERMS_OF_SERVICE.md
```

---

## Documentation

- [Architecture & Cryptography](docs/ARCHITECTURE.md)
- [Design Reference (Stitch → JavaFX)](docs/DESIGN_REFERENCE.md)
- [Windows Packaging Guide (`jpackage`)](docs/WINDOWS_PACKAGING.md)
- [Security Policy](SECURITY.md)
- [Terms of Service](TERMS_OF_SERVICE.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Changelog](CHANGELOG.md)

---

## License

This project is licensed under the [MIT License](LICENSE).
