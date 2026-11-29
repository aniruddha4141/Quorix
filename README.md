<div align="center">

# Quorix – Desktop Password Manager

**Offline-first, zero-knowledge desktop password manager built with Java 21, JavaFX, FXML, JavaFX CSS, and SQLite.**

[![Java](https://img.shields.io/badge/Java-21%20LTS-ED8B00?logo=openjdk&logoColor=white)](https://adoptium.net/)
[![JavaFX](https://img.shields.io/badge/JavaFX-21.0.5-007396?logo=java&logoColor=white)](https://openjfx.io/)
[![SQLite](https://img.shields.io/badge/SQLite-JDBC%203.47-003B57?logo=sqlite&logoColor=white)](https://www.sqlite.org/)
[![Encryption](https://img.shields.io/badge/Encryption-AES--256--GCM%20%7C%20PBKDF2-603CE2)](SECURITY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-4ADE80.svg)](LICENSE)

</div>

---

## Overview

**Quorix** is a native JavaFX desktop password manager designed for local cryptographic privacy, zero cloud telemetry, and daily speed. All sensitive credential data is encrypted on-device with **AES-256-GCM** using keys derived via **PBKDF2-HMAC-SHA256** before touching `quorix.db`.

Its UI is built from the Quorix design system in native JavaFX layouts, FXML templates, vector `SVGPath` icons, bundled `Inter` and `JetBrains Mono` typography, and four dynamically switchable CSS themes.

---

## Features

- **Welcome & Setup Wizard**: 3-step vault creation with owner identifier, Master Password strength & entropy meter, optional hint, zero-knowledge acknowledgement, and initial security preferences.
- **Lock & Unlock Vault**: Authenticated unlock with password visibility toggle, locked item counter, password hint modal, vault reset option, and automatic inactivity/minimize locking.
- **Dashboard**: Real-time SQLite-backed KPIs (total accounts, favorites, weak passwords, reused passwords), Security Health Score banner, and recently accessed / recently added lists.
- **All Passwords**: Live search (`Ctrl+K`), category filter pills, sorting (`Recently updated`, `Name A–Z`, `Security status`), List & Grid views, favorite pinning, copy, inspect, edit, and delete confirmation.
- **Favorites**: Dedicated 3-column action card view with strength indicators and one-click copy.
- **Categories**: 7 default categories (`Work`, `Banking`, `Email`, `Social Media`, `Shopping`, `Entertainment`, `Other`) plus custom folder creation, renaming, and safe deletion with automatic reassignment.
- **Add / Edit Password**: Encrypted fields, visibility toggle, inline `SecureRandom` password generator, live strength bar, and validation.
- **Password Details**: Masked/revealed password display, copy username, copy password with auto-clear clipboard timer, notes, and timestamps.
- **Password Generator**: `SecureRandom`-backed generator (8–64 characters), uppercase/lowercase/numbers/symbols toggles, ambiguous character exclusion (`0, O, I, l, 1`), live entropy bits, and direct credential creation.
- **Security Audit**: 100% local scan flagging weak passwords, reused passwords, and duplicate domain/username entries with direct remediation actions.
- **Settings**: Instant runtime switching across all **4 themes**, auto-lock timeout, clipboard auto-clear timer, lock-on-minimize toggle, Master Password change (atomic DEK re-wrapping), and application diagnostics.
- **Backup & Restore**: Export and import versioned `.quorixvault` archives sealed with AES-256-GCM, with integrity validation and `Merge` / `Replace` restore modes.

---

## Themes

Quorix ships with all four Stitch themes, switchable live from **Settings → Appearance** and persisted in SQLite:

| Theme | Style | Background | Primary | Primary Container |
| :--- | :--- | :--- | :--- | :--- |
| **Quorix Dark (Default)** | Deep obsidian-navy | `#0B0E17` | `#CABEFF` | `#603CE2` |
| **Daylight Porcelain** | Crisp light mode | `#F8F9FF` | `#1E30B2` | `#3B4CCA` |
| **Emerald Cipher** | Dark pine-charcoal | `#0B1612` | `#68DBA9` | `#006C4A` |
| **Nordic Frost** | Arctic fjord-slate | `#0E141C` | `#93CCFF` | `#006398` |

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
java -jar target/quorix-2.4.0.jar
```
On Windows, you can also run [`run-quorix.bat`](run-quorix.bat).  
To override the SQLite database location (defaults to `%USERPROFILE%\.quorix\quorix.db`):
```bash
java -Dquorix.db.path=./quorix.db -jar target/quorix-2.4.0.jar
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
│   ├── ARCHITECTURE.md             # System, database, and cryptographic architecture
│   ├── DESIGN_REFERENCE.md         # Screen, layout, and theme token specification
│   └── WINDOWS_PACKAGING.md        # Windows .exe / .msi packaging with jpackage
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
