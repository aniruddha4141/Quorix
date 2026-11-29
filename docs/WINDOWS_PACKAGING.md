# Windows Packaging Guide (`jpackage`)

This guide explains how to package **Quorix** into a standalone Windows application directory (`app-image`) or Windows installer (`.exe` / `.msi`) with an embedded Java 21 runtime.

---

## Prerequisites

- **Java 21 JDK** (includes `jpackage`)
- **Apache Maven 3.9+**
- *(Optional, for `.exe` / `.msi` installers)* **WiX Toolset 3.x+** on `PATH`

---

## 1. Build the Shaded JAR

From the repository root:

```powershell
mvn clean package
```

This produces `target\quorix-2.4.0.jar` containing all application classes, resources, JavaFX Windows native libraries, SQLite JDBC, and Jackson dependencies.

---

## 2. Stage Input Directory

`jpackage` packages everything inside `--input`, so place only the shaded JAR in a clean staging folder:

```powershell
New-Item -ItemType Directory -Force -Path dist-input | Out-Null
Copy-Item target\quorix-2.4.0.jar dist-input\ -Force
```

---

## 3. Create Portable Windows App Image

Generates `dist\Quorix\Quorix.exe` with an embedded runtime (no WiX required):

```powershell
jpackage `
  --type app-image `
  --name "Quorix" `
  --app-version "2.4.0" `
  --vendor "Quorix" `
  --description "Quorix – Desktop Password Manager" `
  --input dist-input `
  --main-jar quorix-2.4.0.jar `
  --main-class com.quorix.passwordmanager.QuorixLauncher `
  --dest dist
```

---

## 4. Create Windows Installer (`.exe` or `.msi`)

Requires WiX Toolset installed:

```powershell
jpackage `
  --type exe `
  --name "Quorix" `
  --app-version "2.4.0" `
  --vendor "Quorix" `
  --description "Quorix – Desktop Password Manager" `
  --input dist-input `
  --main-jar quorix-2.4.0.jar `
  --main-class com.quorix.passwordmanager.QuorixLauncher `
  --win-dir-chooser `
  --win-menu `
  --win-shortcut `
  --dest installer
```

---

## Vault Data Location

Installed builds store encrypted vault data in `%USERPROFILE%\.quorix\quorix.db` so user data remains writable outside `C:\Program Files\Quorix`.
